package bo.aportaya.nucleofinanciero.aplicacion;

import static bo.aportaya.nucleofinanciero.aplicacion.ReglasDeEjecucion.SERVICIO_PUBLICIDAD;
import static bo.aportaya.nucleofinanciero.aplicacion.ReglasDeEjecucion.bloquearEnOrden;
import static bo.aportaya.nucleofinanciero.aplicacion.ReglasDeEjecucion.comoOperacion;
import static bo.aportaya.nucleofinanciero.aplicacion.ReglasDeEjecucion.exigirServicio;
import static bo.aportaya.nucleofinanciero.aplicacion.ReglasDeEjecucion.sinCuentaDeSistema;

import bo.aportaya.nucleofinanciero.dominio.VigenciaDeRetencion.Motivo;
import bo.aportaya.nucleofinanciero.dominio.puertos.CotizadorDeComision;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.CuentasDeSistemaRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.LibroDeBilletera;
import bo.aportaya.nucleofinanciero.infraestructura.LibroDeBilletera.Pata;
import bo.aportaya.nucleofinanciero.infraestructura.LibroDeBilletera.Vinculos;
import bo.aportaya.nucleofinanciero.infraestructura.MovimientoBilleteraRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.RetencionRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.RetencionRepositorio.Retencion;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.math.RoundingMode;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-13 / CU-139 · Pagar al aliado la compra de la tienda (CORR-C H5): ejecuta la retencion {@code COMPRA_A_ALIADO}
 * y escribe el asiento en la <b>misma transaccion</b>. Solo {@code SERVICIO_PUBLICIDAD}, que llama cuando el aliado
 * confirma la entrega; una sesion de usuario final recibe 403 aunque opere su billetera.
 *
 * <p><b>Nada lo dicta quien llama.</b> No lleva cuerpo: el importe es exactamente lo retenido (el precio que
 * {@code publicidad} fijo del lado del servidor al comprar) y la comision la informa {@code tarifas} por su contrato
 * (hecho generador {@code COMPRA_A_ALIADO}; hoy no tiene concepto y responde gratuita = 0, decision de Pablo del
 * 2026-12-04). Si {@code tarifas} no contesta, NO se paga (AP-CU13-11, falla cerrado): pagar sin saber el reparto es
 * adivinar de quien es la plata. A quien de los aliados le corresponde lo lleva {@code publicidad} en la compra: el
 * libro acredita UNA obligacion con aliados por moneda (R-BIL-25), sin preguntarle de vuelta a publicidad (eso seria
 * una cadena de tres saltos, regla 98.2.5).
 *
 * <p><b>Asiento</b> (regla 91.1): debito a la billetera de la persona por el precio; credito a la obligacion con
 * aliados por {@code precio - comision} y, solo si la comision es mayor que cero, credito a ingresos de la plataforma
 * por la comision. Redondeo: la comision llega de {@code tarifas} ya en 2 decimales ({@code Dinero} rechaza mas, nunca
 * redondea en silencio); si tarifas la calcula por porcentaje la redondea ella (HALF_EVEN, CU-30) y el resto del precio
 * es del aliado: {@code alAliado = precio - comision} es exacto y no deja residuo que se pierda.
 * El organizador no aparece (RN-18).
 *
 * <p><b>Idempotencia</b>: por clave (R-BIL-06) y por hecho, la retencion (R-BIL-24, {@code uq_tx_compra_aliado_origen}):
 * repetir devuelve la misma transaccion sin otro asiento. Si el vencimiento la libero antes, AP-CU13-03 y publicidad
 * cierra la compra como vencida (REV-C R-C-04a).
 */
@Service
public class CU13PagarAlAliado {

    static final String ORIGEN = "COMPRA_A_ALIADO";

    private final Datos datos;
    private final CuentaBilleteraRepositorio cuentas;
    private final RetencionRepositorio retenciones;
    private final CuentasDeSistemaRepositorio sistema;
    private final CU13RetenerSaldo cu13;
    private final LibroDeBilletera libro;
    private final AsientoEspejoDeSalida asientos;
    private final MovimientoBilleteraRepositorio movimientos;
    private final CotizadorDeComision tarifas;
    private final Outbox outbox;
    private final Reloj reloj;

    public CU13PagarAlAliado(
            Datos datos,
            CuentaBilleteraRepositorio cuentas,
            RetencionRepositorio retenciones,
            CuentasDeSistemaRepositorio sistema,
            CU13RetenerSaldo cu13,
            LibroDeBilletera libro,
            AsientoEspejoDeSalida asientos,
            MovimientoBilleteraRepositorio movimientos,
            CotizadorDeComision tarifas,
            Outbox outbox,
            Reloj reloj) {
        this.datos = datos;
        this.cuentas = cuentas;
        this.retenciones = retenciones;
        this.sistema = sistema;
        this.cu13 = cu13;
        this.libro = libro;
        this.asientos = asientos;
        this.movimientos = movimientos;
        this.tarifas = tarifas;
        this.outbox = outbox;
        this.reloj = reloj;
    }

    /**
     * Marca que la entrega se confirmo y el pago esta en curso: desde aca el vencimiento ya no la libera (REV-C
     * R-C-04a, paso 4). Idempotente: marcarla de nuevo no cambia nada.
     */
    @Transactional
    public void marcarEjecucionPendiente(UUID retencionId, ContextoSesion llamador) {
        exigirServicio(llamador, SERVICIO_PUBLICIDAD, CodigoError.de(13, 9));
        datos.conContexto(comoOperacion(llamador), dsl -> {
            Retencion retencion = deCompra(dsl, retencionId);
            if (!retenciones.marcarEjecucionPendiente(dsl, retencion.id())) {
                throw new ErrorDeNegocio(
                        CodigoError.de(13, 3),
                        "Esa retencion ya no esta vigente: no admite mas operaciones.",
                        Map.of(
                                "estado",
                                retenciones.ver(dsl, retencionId).orElseThrow().estado()));
            }
            return null;
        });
    }

    /**
     * La persona cancelo su compra antes de la entrega: la plata vuelve a su disponible (revision F1-bis). Es el unico
     * cierre manual de una retencion {@code COMPRA_A_ALIADO}: el titular no la cierra por {@code /cierre}, porque el
     * destino de esa plata lo decide el flujo de la compra. Solo LIBERA, y el {@code UPDATE} de cierre rechaza la que ya
     * tiene la entrega confirmada (AP-CU13-03): esa solo se paga.
     */
    @Transactional
    public CU13RetenerSaldo.SalidaCierre liberar(UUID retencionId, ContextoSesion llamador) {
        exigirServicio(llamador, SERVICIO_PUBLICIDAD, CodigoError.de(13, 9));
        ContextoSesion ctx = comoOperacion(llamador);
        return datos.conContexto(ctx, dsl -> {
            Retencion retencion = deCompra(dsl, retencionId);
            return cu13.liberarDentroDe(dsl, retencion.id(), ctx);
        });
    }

    @Transactional
    public SalidaPago pagar(UUID retencionId, String claveIdempotencia, ContextoSesion llamador) {
        exigirServicio(llamador, SERVICIO_PUBLICIDAD, CodigoError.de(13, 9));
        ContextoSesion ctx = comoOperacion(llamador);
        return datos.conContexto(ctx, dsl -> {
            libro.bloquearIdempotencia(dsl, Optional.empty(), ORIGEN, claveIdempotencia);
            // Y de a uno por retencion, aunque traigan claves distintas: el segundo encuentra el pago del primero en
            // vez de
            // cotizar a la par (tarifas le responderia 409, en proceso).
            libro.bloquearIdempotencia(dsl, Optional.empty(), ORIGEN, "retencion|" + retencionId);
            Retencion retencion = deCompra(dsl, retencionId);
            Optional<UUID> previa = libro.porClaveIdempotencia(dsl, Optional.empty(), ORIGEN, claveIdempotencia)
                    .or(() -> libro.porOrigen(dsl, ORIGEN, retencion.id()));
            if (previa.isPresent()) {
                return repetida(dsl, previa.get(), retencion);
            }
            if (!"VIGENTE".equals(retencion.estado())) {
                throw new ErrorDeNegocio(
                        CodigoError.de(13, 3),
                        "Esa retencion ya esta " + retencion.estado() + ": no admite mas operaciones.",
                        Map.of("estado", retencion.estado()));
            }
            Dinero precio = retencion.monto();
            Dinero comision = tarifas.costoDe(ORIGEN, retencion.id(), precio, ClaveDeComision.de(retencion.id()))
                    .orElseThrow(() -> new ErrorDeNegocio(
                            CodigoError.de(13, 11),
                            "No se pudo saber la comision de la compra: no se paga sin conocer el reparto."));
            Dinero alAliado = repartir(precio, comision);
            Dinero comisionRedondeada = precio.menos(alAliado);

            UUID duena = retencion.cuentaId();
            UUID obligacion = sistema.obligacionConAliados(dsl, precio.moneda())
                    .orElseThrow(() -> sinCuentaDeSistema("la obligacion con aliados", precio.moneda()));
            // MKT Ola 2 (CU-148, ADR-065): con socio, lo del aliado se acredita a SU cuenta SOCIO_COMERCIAL (abierta si
            // falta, R-BIL-34), cuya cuenta contable es la misma obligacion. Sin socio, la obligacion como en 1.9.0.
            UUID acreedora = retencion.socioComercialId().isPresent()
                    ? cuentas.deSocioAbriendoSiFalta(
                            dsl,
                            retencion.socioComercialId().get(),
                            precio.moneda(),
                            cuentas.politicaVigente(dsl, precio.moneda()),
                            cuentas.cuentaContableDe(dsl, obligacion),
                            reloj.ahora().atOffset(ZoneOffset.UTC))
                    : obligacion;
            var patas = new ArrayList<Pata>();
            patas.add(Pata.debito(duena, precio, "Compra en la tienda de aliados"));
            patas.add(Pata.credito(
                    acreedora,
                    alAliado,
                    acreedora.equals(obligacion)
                            ? "Obligacion con el aliado por liquidar"
                            : "Venta liberada al socio"));
            var involucradas = new ArrayList<UUID>(java.util.List.of(duena, acreedora));
            if (!comisionRedondeada.esCero()) {
                UUID ingresos = sistema.ingresosDePlataforma(dsl, precio.moneda())
                        .orElseThrow(() -> sinCuentaDeSistema("la cuenta de ingresos", precio.moneda()));
                patas.add(Pata.credito(ingresos, comisionRedondeada, "Comision por compra a aliado"));
                involucradas.add(ingresos);
            }

            bloquearEnOrden(dsl, cuentas, involucradas);
            var cuando = reloj.ahora().atOffset(ZoneOffset.UTC);
            cu13.ejecutarDentroDe(dsl, retencion.id(), cuando, ctx);
            UUID transaccionId = UUID.randomUUID();
            // Con socio, el asiento lo escribe su consumidor (AsentarEnElMayorLoDelSocio); sin socio no lo haria nadie.
            Optional<UUID> asiento = acreedora.equals(obligacion)
                    ? Optional.of(Datos.comoSistema(
                            dsl,
                            () -> asientos.asentar(
                                    dsl,
                                    transaccionId,
                                    duena,
                                    patas,
                                    "Compra a un aliado, retencion " + retencion.id(),
                                    ctx)))
                    : Optional.empty();
            libro.registrarVinculada(
                    dsl,
                    transaccionId,
                    ORIGEN,
                    ORIGEN,
                    retencion.id(),
                    "API",
                    precio,
                    claveIdempotencia,
                    Optional.empty(),
                    patas,
                    new Vinculos(Optional.empty(), asiento),
                    cuando);

            outbox.emitir(
                    dsl,
                    new EventoDominio(
                            "nucleo_financiero.pago_a_aliado_asentado",
                            "transaccion_billetera",
                            transaccionId,
                            Map.of(
                                    "transaccionId", transaccionId.toString(),
                                    "retencionId", retencion.id().toString(),
                                    "compraId",
                                            retencion
                                                    .referenciaId()
                                                    .map(UUID::toString)
                                                    .orElse(""),
                                    "monto", precio.monto().toPlainString(),
                                    "montoAlAliado", alAliado.monto().toPlainString(),
                                    "comision", comisionRedondeada.monto().toPlainString(),
                                    "moneda", precio.moneda().name()),
                            UUID.fromString(ctx.traza().id())));
            return new SalidaPago(transaccionId, retencion.id(), alAliado, comisionRedondeada, false);
        });
    }

    /**
     * Lo que le toca al aliado: precio menos comision, con la comision acotada a [0, precio). Una comision igual al
     * precio dejaria al aliado sin nada y una linea de 0, que el libro no admite: se rechaza.
     */
    static Dinero repartir(Dinero precio, Dinero comision) {
        if (comision.moneda() != precio.moneda()) {
            throw new ErrorDeNegocio(CodigoError.de(13, 6), "La comision no esta en la moneda de la compra.");
        }
        var c = comision.monto().setScale(2, RoundingMode.HALF_EVEN);
        if (c.signum() < 0 || c.compareTo(precio.monto()) >= 0) {
            throw new ErrorDeNegocio(
                    CodigoError.de(13, 6), "La comision informada no es menor que el precio: no se paga.");
        }
        return Dinero.de(precio.monto().subtract(c), precio.moneda());
    }

    private Retencion deCompra(DSLContext dsl, UUID retencionId) {
        Retencion retencion = retenciones
                .ver(dsl, retencionId)
                .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(13, 3), "Esa retencion no existe."));
        if (!Motivo.COMPRA_A_ALIADO.name().equals(retencion.motivo())) {
            throw new ErrorDeNegocio(
                    CodigoError.de(13, 5),
                    "Esa retencion es por " + retencion.motivo() + ", no por " + Motivo.COMPRA_A_ALIADO + ".");
        }
        return retencion;
    }

    /** La misma clave o el mismo hecho: la transaccion que ya existe, sin otro asiento. */
    private SalidaPago repetida(DSLContext dsl, UUID transaccionId, Retencion retencion) {
        var previa = libro.resumen(dsl, transaccionId).orElseThrow();
        if (!ORIGEN.equals(previa.tipo()) || !previa.origenId().equals(retencion.id())) {
            throw new ErrorDeNegocio(CodigoError.de(13, 4), "La clave de idempotencia ya identifica otra operacion.");
        }
        var moneda = retencion.monto().moneda();
        UUID acreedora = retencion.socioComercialId().isPresent()
                ? cuentas.deSocio(dsl, retencion.socioComercialId().get(), moneda)
                        .orElseThrow()
                : sistema.obligacionConAliados(dsl, moneda).orElseThrow();
        Dinero alAliado = movimientos.montoAcreditadoA(dsl, transaccionId, acreedora, moneda);
        return new SalidaPago(
                transaccionId, retencion.id(), alAliado, retencion.monto().menos(alAliado), true);
    }

    public record SalidaPago(
            UUID transaccionId, UUID retencionId, Dinero montoAlAliado, Dinero comision, boolean repetida) {}
}
