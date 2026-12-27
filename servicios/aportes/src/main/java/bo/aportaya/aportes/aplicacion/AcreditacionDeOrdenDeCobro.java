package bo.aportaya.aportes.aplicacion;

import bo.aportaya.aportes.aplicacion.CU21CobrarAporte.EntradaCobro;
import bo.aportaya.aportes.dominio.MotivoSinAplicar;
import bo.aportaya.aportes.infraestructura.ObligacionRepositorio;
import bo.aportaya.aportes.infraestructura.OrdenCobroRepositorio;
import bo.aportaya.aportes.infraestructura.OrdenCobroRepositorio.Orden;
import bo.aportaya.aportes.infraestructura.PagoEnProcesoRepositorio;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * H3.S1.M3 · lo que pasa con una orden de cobro cuando la pasarela confirma el pago por webhook firmado: la orden pasa a
 * PAGADA y el cobro se registra por {@link CU21CobrarAporte}, que en la MISMA transacción deja el aviso
 * {@code aportes.aporte_cobrado} en la bandeja de salida (outbox) para que {@code nucleo-financiero} lo asiente.
 *
 * <p>El cobro lleva la clave {@code orden:<id>}: aunque el webhook se procese dos veces, el pago es uno solo.
 * Se rechaza ANTES de marcar la orden pagada si la obligación no admite el monto (un cobro que no se puede aplicar no
 * deja la orden en PAGADA a medias). Lo que no se acredita no se pierde: quien llama lo registra ({@link PagosSinAplicar}).
 *
 * <p>Una orden VENCIDA se acredita igual si la cuota se sigue debiendo: la persona pago y la plata entro.
 *
 * <p><b>La linea de comision (H3.S8.M3, D21).</b> Lo que la pasarela confirma es el TOTAL del QR (cuota + comision de
 * Pasanaku). A la obligacion se le acredita SOLO la cuota ({@link Orden#cuota()}): la comision nunca entra al pozo. Si la
 * orden lleva comision, en la MISMA transaccion queda el aviso {@code aportes.comision_de_orden_cobrada} en el outbox
 * ({@code contratos/pactos/aportes-tarifas-comision-cobrada.json}) para que `tarifas` la devengue y la asiente aparte,
 * una sola vez por orden (su clave es {@code orden:<id>:comision}).
 */
@Component
public class AcreditacionDeOrdenDeCobro {

    public record Resultado(boolean aplicada, UUID pagoId, MotivoSinAplicar motivo) {
        static Resultado sinAplicar(MotivoSinAplicar motivo) {
            return new Resultado(false, null, motivo);
        }
    }

    private final OrdenCobroRepositorio ordenes;
    private final ObligacionRepositorio obligaciones;
    private final CU21CobrarAporte cobro;
    private final Outbox outbox;
    private final PagoEnProcesoRepositorio enProceso = new PagoEnProcesoRepositorio();

    public AcreditacionDeOrdenDeCobro(
            OrdenCobroRepositorio ordenes, ObligacionRepositorio obligaciones, CU21CobrarAporte cobro, Outbox outbox) {
        this.ordenes = ordenes;
        this.obligaciones = obligaciones;
        this.cobro = cobro;
        this.outbox = outbox;
    }

    static final String TIPO_COMISION_COBRADA = "aportes.comision_de_orden_cobrada";

    public Optional<Orden> orden(DSLContext dsl, String referencia) {
        return ordenes.porReferencia(dsl, referencia);
    }

    public Resultado aplicar(DSLContext dsl, Orden orden, Optional<Dinero> pagado, OffsetDateTime ahora) {
        if (pagado.isEmpty()) {
            return Resultado.sinAplicar(MotivoSinAplicar.IMPORTE_ILEGIBLE);
        }
        // Con el candado de la cuota: dos QR de la misma cuota pagados a la vez se ponen en fila, y el segundo la ve
        // cerrada
        // en vez de chocar y deshacer todo su aviso.
        var obligacion = obligaciones.bloquear(dsl, orden.obligacionId());
        if ("PAGADA".equals(ordenes.porId(dsl, orden.id()).orElseThrow().estado())) {
            return Resultado.sinAplicar(MotivoSinAplicar.ORDEN_YA_PAGADA);
        }
        if (pagado.get().monto().compareTo(orden.monto()) != 0
                || !pagado.get().moneda().name().equals(orden.moneda())) {
            return Resultado.sinAplicar(MotivoSinAplicar.IMPORTE_DISTINTO);
        }
        if (orden.usuarioPagadorId() == null) {
            return Resultado.sinAplicar(MotivoSinAplicar.SIN_PAGADOR);
        }
        if (obligacion.isPresent() && enProceso.hayEn(dsl, orden.obligacionId())) {
            return Resultado.sinAplicar(MotivoSinAplicar.PAGO_EN_PROCESO);
        }
        if (obligacion.isEmpty()
                || "PAGADO".equals(obligacion.get().estado())
                || "ANULADO".equals(obligacion.get().estado())
                || cuota(orden).esMayorQue(obligacion.get().saldo().pendiente())) {
            return Resultado.sinAplicar(MotivoSinAplicar.CUOTA_CERRADA);
        }
        if (!ordenes.marcarPagada(dsl, orden.id())) {
            return Resultado.sinAplicar(MotivoSinAplicar.ORDEN_YA_PAGADA);
        }
        var ctx = ContextoSesion.de(
                orden.usuarioPagadorId(),
                "PARTICIPANTE",
                new Traza(UUID.randomUUID().toString()));
        var salida = cobro.acreditar(
                new EntradaCobro(
                        "orden:" + orden.id(),
                        orden.obligacionId(),
                        cuota(orden),
                        Dinero.cero(Moneda.valueOf(orden.moneda())),
                        "QR_INTEROPERABLE",
                        orden.referenciaUnica(),
                        Optional.ofNullable(orden.proveedorId()),
                        true),
                ctx);
        if (orden.montoComision().signum() > 0) {
            outbox.emitir(dsl, avisoDeComision(orden, obligacion.get().grupoId(), salida.pagoId(), ahora, ctx));
        }
        return new Resultado(true, salida.pagoId(), null);
    }

    /** Lo que llega al pozo: el total de la orden sin la linea de comision. */
    private static Dinero cuota(Orden orden) {
        return Dinero.de(orden.cuota(), Moneda.valueOf(orden.moneda()));
    }

    /**
     * El payload EXACTO del pacto: identificadores, la comision con su moneda y la hora del cobro. Sin datos de personas
     * mas alla del identificador de quien paga (el que `tarifas` necesita para el devengo).
     */
    static EventoDominio avisoDeComision(
            Orden orden, UUID grupoId, UUID pagoId, OffsetDateTime ahora, ContextoSesion ctx) {
        return new EventoDominio(
                TIPO_COMISION_COBRADA,
                "orden_cobro",
                orden.id(),
                Map.of(
                        "ordenId", orden.id().toString(),
                        "obligacionId", orden.obligacionId().toString(),
                        "pagoId", pagoId.toString(),
                        "grupoId", grupoId.toString(),
                        "usuarioId", orden.usuarioPagadorId().toString(),
                        "cotizacionId", orden.cotizacionComisionId().toString(),
                        "monto",
                                Dinero.de(orden.montoComision(), Moneda.valueOf(orden.moneda()))
                                        .toString(),
                        "moneda", orden.moneda(),
                        "cobradoEn",
                                ahora.withOffsetSameInstant(ZoneOffset.UTC)
                                        .format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)),
                UUID.fromString(ctx.traza().id()));
    }
}
