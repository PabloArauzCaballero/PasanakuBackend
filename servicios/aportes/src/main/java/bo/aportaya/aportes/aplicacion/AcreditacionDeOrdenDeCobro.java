package bo.aportaya.aportes.aplicacion;

import bo.aportaya.aportes.aplicacion.CU21CobrarAporte.EntradaCobro;
import bo.aportaya.aportes.infraestructura.ObligacionRepositorio;
import bo.aportaya.aportes.infraestructura.OrdenCobroRepositorio;
import bo.aportaya.aportes.infraestructura.OrdenCobroRepositorio.Orden;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Traza;
import java.time.OffsetDateTime;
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
 * deja la orden en PAGADA a medias).
 */
@Component
public class AcreditacionDeOrdenDeCobro {

    public record Resultado(boolean aplicada, UUID pagoId, String motivo) {}

    private final OrdenCobroRepositorio ordenes;
    private final ObligacionRepositorio obligaciones;
    private final CU21CobrarAporte cobro;

    public AcreditacionDeOrdenDeCobro(
            OrdenCobroRepositorio ordenes, ObligacionRepositorio obligaciones, CU21CobrarAporte cobro) {
        this.ordenes = ordenes;
        this.obligaciones = obligaciones;
        this.cobro = cobro;
    }

    public Optional<Orden> orden(DSLContext dsl, String referencia) {
        return ordenes.porReferencia(dsl, referencia);
    }

    public Resultado aplicar(DSLContext dsl, Orden orden, Optional<Dinero> pagado, OffsetDateTime ahora) {
        if (pagado.isEmpty()
                || pagado.get().monto().compareTo(orden.monto()) != 0
                || !pagado.get().moneda().name().equals(orden.moneda())) {
            return new Resultado(false, null, "el monto o la moneda no coinciden con la orden");
        }
        if (orden.usuarioPagadorId() == null) {
            return new Resultado(false, null, "la orden no declara quien paga");
        }
        var obligacion = obligaciones.ver(dsl, orden.obligacionId());
        if (obligacion.isEmpty()
                || "PAGADO".equals(obligacion.get().estado())
                || "ANULADO".equals(obligacion.get().estado())
                || pagado.get().esMayorQue(obligacion.get().saldo().pendiente())) {
            return new Resultado(false, null, "la obligacion no admite este pago");
        }
        if (!ordenes.marcarPagadaSiVigente(dsl, orden.id(), ahora)) {
            return new Resultado(false, null, "la orden esta vencida o ya no esta abierta");
        }
        var ctx = ContextoSesion.de(
                orden.usuarioPagadorId(),
                "PARTICIPANTE",
                new Traza(UUID.randomUUID().toString()));
        var salida = cobro.acreditar(
                new EntradaCobro(
                        "orden:" + orden.id(),
                        orden.obligacionId(),
                        pagado.get(),
                        Dinero.cero(Moneda.valueOf(orden.moneda())),
                        "QR_INTEROPERABLE",
                        orden.referenciaUnica(),
                        Optional.ofNullable(orden.proveedorId()),
                        false,
                        true),
                ctx);
        return new Resultado(true, salida.pagoId(), null);
    }
}
