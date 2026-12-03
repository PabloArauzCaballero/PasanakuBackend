package bo.aportaya.entregas.aplicacion;

import bo.aportaya.entregas.dominio.puertos.CancelacionDeDesembolso;
import bo.aportaya.entregas.dominio.puertos.CancelacionDeDesembolso.Respuesta;
import bo.aportaya.entregas.dominio.puertos.CancelacionDeDesembolso.Resultado;
import bo.aportaya.entregas.infraestructura.DesembolsoRepositorio;
import bo.aportaya.entregas.infraestructura.RetencionDeOrdenRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionOperations;

/**
 * CU-28 · R10-18 / R10-23 · anular una orden de desembolso RETENIDA para que la entrega vuelva a admitir una orden.
 *
 * <p>Acto de OPERADOR con permiso ENTREGA_EJECUTAR (la pagina), segundo factor atado a la ORDEN y a su monto (REV-13
 * B6: {@code recurso} = el id de la orden, {@link ExigenciaDeStepUp.Acto#ANULAR_DESEMBOLSO}) y cuatro ojos: no la anula quien la emitio (R-SEG-04, tambien en la
 * base). No se anula una RETENIDA con pago informado: la plata salio y anular habilitaria un segundo pago.
 *
 * <p>R10-23 · <b>nunca dos pagos</b>. Si la orden llego al proveedor (intento PENDIENTE o TIMEOUT), puede pagarse tarde:
 * se pide la cancelacion al proveedor FUERA de la transaccion (invariante 6) y mientras tanto la orden queda
 * ANULACION_PENDIENTE, que sigue viva (la entrega no admite otra orden). Confirma → CANCELADA con su referencia; no
 * contesta o no se sabe → sigue pendiente (202; repetir la anulacion vuelve a preguntar; R10-25: otro operador que no
 * la emitio tambien puede retomarla, con su propia evidencia); rechaza → vuelve a RETENIDA con
 * incidencia CRITICA (409 AP-CU28-21). Si el proveedor ya contesto un fallo (sin intento abierto) se anula directo.
 *
 * <p>Idempotente: repetir la anulacion de la misma persona devuelve la orden anulada ({@code esNueva = false}) o vuelve
 * a preguntar si sigue pendiente, sin pedir otra evidencia. No hay asiento que revertir: el de un desembolso solo viaja
 * al acreditarse.
 */
@Service
public class CU28AnularOrden {

    private static final org.slf4j.Logger BITACORA = org.slf4j.LoggerFactory.getLogger(CU28AnularOrden.class);
    static final int MOTIVO_MINIMO = 10;
    static final int MOTIVO_MAXIMO = 300;
    static final String PENDIENTE = "ANULACION_PENDIENTE";

    private final Datos datos;
    private final DesembolsoRepositorio desembolsos;
    private final RetencionDeOrdenRepositorio retenciones;
    private final ExigenciaDeStepUp stepUp;
    private final CancelacionDeDesembolso proveedor;
    private final TransactionOperations transaccion;
    private final Reloj reloj;
    private final int slaHoras;

    public CU28AnularOrden(
            Datos datos,
            DesembolsoRepositorio desembolsos,
            RetencionDeOrdenRepositorio retenciones,
            ExigenciaDeStepUp stepUp,
            CancelacionDeDesembolso proveedor,
            TransactionOperations transaccion,
            Reloj reloj,
            @Value("${aportaya.incidencia-cuenta-destino.sla}") Duration sla) {
        this.datos = datos;
        this.desembolsos = desembolsos;
        this.retenciones = retenciones;
        this.stepUp = stepUp;
        this.proveedor = proveedor;
        this.transaccion = transaccion;
        this.reloj = reloj;
        this.slaHoras = (int) sla.toHours();
    }

    /** Sin {@code @Transactional}: cada paso abre la suya y la llamada al proveedor queda afuera de las dos. */
    public Salida anular(UUID ordenId, String motivo, String evidenciaMfa, ContextoSesion ctx) {
        ActoDeOperador.exigir(ctx, CodigoError.de(28, 14)); // antes de la base, como emitir
        String limpio = motivo == null ? "" : motivo.strip();
        if (limpio.length() < MOTIVO_MINIMO || limpio.length() > MOTIVO_MAXIMO) {
            throw new ErrorDeNegocio(
                    CodigoError.de(28, 18),
                    "Explica por que se anula la orden (entre " + MOTIVO_MINIMO + " y " + MOTIVO_MAXIMO
                            + " caracteres).");
        }
        Paso paso = transaccion.execute(t -> pedir(ordenId, limpio, evidenciaMfa, ctx));
        if (paso.salida() != null) {
            return paso.salida();
        }
        Respuesta respuesta;
        try {
            respuesta = proveedor.cancelar(ordenId, paso.proveedorId(), "anulacion-" + ordenId);
        } catch (RuntimeException caida) {
            // Sin respuesta: no se sabe si la orden se ejecuto. Nada se libera (falla cerrado).
            BITACORA.warn("CU-28 · R10-23 el proveedor no contesto la cancelacion: orden={}", ordenId);
            respuesta = Respuesta.desconocida();
        }
        Respuesta contestada = respuesta == null ? Respuesta.desconocida() : respuesta;
        Cierre cierre = transaccion.execute(t -> resolver(ordenId, contestada, ctx));
        if (cierre.rechazo() != null) {
            throw cierre.rechazo(); // despues del commit: la vuelta a RETENIDA y su incidencia quedan escritas
        }
        return cierre.salida();
    }

    private Paso pedir(UUID ordenId, String motivo, String evidenciaMfa, ContextoSesion ctx) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        return datos.conContexto(ctx, dsl -> {
            var orden = desembolsos.bloquear(dsl, ordenId).orElseThrow(() -> new OrdenNoEncontrada(ordenId));
            boolean mia = retenciones
                    .anuladaPor(dsl, ordenId)
                    .filter(ctx.usuarioId()::equals)
                    .isPresent();
            if ("CANCELADA".equals(orden.estado()) && mia) {
                return new Paso(new Salida(orden.id(), orden.entregaId(), "CANCELADA", false), null);
            }
            if (PENDIENTE.equals(orden.estado()) && mia) {
                return new Paso(null, orden.proveedorId()); // vuelve a preguntar, sin otra evidencia
            }
            if (PENDIENTE.equals(orden.estado())) {
                // R10-25 · otro operador la retoma (quien la pidio puede no estar): cuatro ojos y su propia evidencia,
                // atada a esta orden; solo se vuelve a preguntar al proveedor, la orden sigue viva.
                exigirCuatroOjos(dsl, orden.entregaId(), ctx);
                exigirEvidencia(dsl, ctx, orden, evidenciaMfa, ahora);
                BITACORA.info("CU-28 · R10-25 otro operador retoma la anulacion pendiente: orden={}", ordenId);
                return new Paso(null, orden.proveedorId());
            }
            if (!"RETENIDA".equals(orden.estado())) {
                throw new NoAnulable(
                        CodigoError.de(28, 15),
                        "Solo se anula una orden RETENIDA; esta orden esta " + orden.estado() + ".");
            }
            if (retenciones.pagoInformado(dsl, ordenId).isPresent()) {
                throw pagoInformado();
            }
            exigirCuatroOjos(dsl, orden.entregaId(), ctx);
            exigirEvidencia(dsl, ctx, orden, evidenciaMfa, ahora);
            if (retenciones.llegoAlProveedor(dsl, ordenId)) {
                if (!retenciones.pedirAnulacion(dsl, ordenId, ctx.usuarioId(), motivo, ahora)) {
                    throw cambio();
                }
                BITACORA.info("CU-28 · R10-23 anulacion pendiente del proveedor: orden={}", ordenId);
                return new Paso(null, orden.proveedorId());
            }
            if (!retenciones.anular(dsl, ordenId, ctx.usuarioId(), motivo, ahora)) {
                throw cambio();
            }
            retenciones.resolverIncidencias(
                    dsl, orden.entregaId(), "R10-18: orden " + ordenId + " anulada por un operador: " + motivo, ahora);
            retenciones.resolverIncidenciaDeDesenlace(
                    dsl, ordenId, "R10-18: orden " + ordenId + " anulada por un operador: " + motivo, ahora);
            BITACORA.info("CU-28 · Orden de desembolso anulada: orden={}, entrega={}", ordenId, orden.entregaId());
            return new Paso(new Salida(orden.id(), orden.entregaId(), "CANCELADA", true), null);
        });
    }

    private void exigirCuatroOjos(org.jooq.DSLContext dsl, UUID entregaId, ContextoSesion ctx) {
        if (retenciones
                .ejecutorDe(dsl, entregaId)
                .filter(ctx.usuarioId()::equals)
                .isPresent()) {
            throw new ErrorDeNegocio(
                    CodigoError.de(28, 17), "Quien emitio la orden no la anula: la anula otro operador.");
        }
    }

    /** REV-13 B6 · la evidencia se ata a la ORDEN (no a la entrega) y a su monto; el consumo queda en la entrega. */
    private void exigirEvidencia(
            org.jooq.DSLContext dsl,
            ContextoSesion ctx,
            DesembolsoRepositorio.Orden orden,
            String evidenciaMfa,
            OffsetDateTime ahora) {
        stepUp.exigirAtada(
                dsl,
                ctx,
                orden.entregaId(),
                orden.id(),
                orden.monto(),
                evidenciaMfa,
                ExigenciaDeStepUp.Acto.ANULAR_DESEMBOLSO,
                ahora);
    }

    private Cierre resolver(UUID ordenId, Respuesta respuesta, ContextoSesion ctx) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        return datos.conContexto(ctx, dsl -> {
            var orden = desembolsos.bloquear(dsl, ordenId).orElseThrow(() -> new OrdenNoEncontrada(ordenId));
            if (!PENDIENTE.equals(orden.estado())) {
                if ("ACREDITADA".equals(orden.estado())
                        || retenciones.pagoInformado(dsl, ordenId).isPresent()) {
                    // R10-40: el pago se confirmo mientras se le preguntaba al proveedor (la orden se acredito, o quedo
                    // RETENIDA con el pago anotado). No hay anulacion posible. Si ademas el proveedor dice que SI
                    // cancelo,
                    // se contradice: incidencia CRITICA (una por referencia de cancelacion), nada se mueve.
                    if (respuesta.resultado() == Resultado.CONFIRMADA
                            && respuesta.referencia() != null
                            && !retenciones.hayIncidenciaDeReferencia(
                                    dsl,
                                    ordenId,
                                    RetencionDeOrdenRepositorio.TIPO_CONTRADICCION,
                                    respuesta.referencia())) {
                        retenciones.abrirIncidencia(
                                dsl,
                                orden.entregaId(),
                                ordenId,
                                respuesta.referencia(),
                                RetencionDeOrdenRepositorio.TIPO_CONTRADICCION,
                                "CRITICA",
                                "R10-40: el proveedor confirmo la cancelacion de la orden " + ordenId + " despues de"
                                        + " confirmar su pago (orden " + orden.estado()
                                        + "): conciliar con el proveedor"
                                        + " si el beneficiario recibio la plata.",
                                slaHoras,
                                ahora);
                        BITACORA.warn("CU-28 · R10-40 el proveedor se contradice: orden={}", ordenId);
                    }
                    return new Cierre(null, pagoInformado());
                }
                // Otro pedido la resolvio mientras se le preguntaba al proveedor.
                return new Cierre(new Salida(orden.id(), orden.entregaId(), orden.estado(), false), null);
            }
            if (retenciones.pagoInformado(dsl, ordenId).isPresent()) {
                // El proveedor informo el pago mientras tanto: la plata salio, no hay anulacion posible.
                retenciones.volverARetenida(dsl, ordenId);
                return new Cierre(null, pagoInformado());
            }
            if (respuesta.resultado() == Resultado.CONFIRMADA && respuesta.referencia() != null) {
                if (!retenciones.confirmarAnulacion(dsl, ordenId, respuesta.referencia())) {
                    return new Cierre(null, cambio());
                }
                retenciones.resolverIncidencias(
                        dsl,
                        orden.entregaId(),
                        "R10-23: orden " + ordenId + " anulada con la cancelacion confirmada por el proveedor",
                        ahora);
                retenciones.resolverIncidenciaDeDesenlace(
                        dsl,
                        ordenId,
                        "R10-23: orden " + ordenId + " anulada con la cancelacion confirmada por el proveedor",
                        ahora);
                BITACORA.info("CU-28 · R10-23 cancelacion confirmada por el proveedor: orden={}", ordenId);
                return new Cierre(new Salida(orden.id(), orden.entregaId(), "CANCELADA", true), null);
            }
            if (respuesta.resultado() == Resultado.RECHAZADA) {
                retenciones.volverARetenida(dsl, ordenId);
                retenciones.abrirIncidencia(
                        dsl,
                        orden.entregaId(),
                        ordenId,
                        "CRITICA",
                        "R10-23: el proveedor no cancelo la orden " + ordenId
                                + ": puede haberla pagado. Sigue RETENIDA; confirmar con el proveedor.",
                        slaHoras,
                        ahora);
                return new Cierre(
                        null,
                        new NoAnulable(
                                CodigoError.de(28, 21),
                                "El proveedor no cancelo la orden (puede haberla pagado): sigue retenida y se abrio una"
                                        + " incidencia."));
            }
            BITACORA.warn("CU-28 · R10-23 la cancelacion sigue sin confirmar: orden={}", ordenId);
            return new Cierre(new Salida(orden.id(), orden.entregaId(), PENDIENTE, true), null);
        });
    }

    private static NoAnulable pagoInformado() {
        return new NoAnulable(
                CodigoError.de(28, 16),
                "El proveedor informo que esta orden se pago: no se anula (habilitaria un segundo pago). Se resuelve"
                        + " por la incidencia abierta.");
    }

    private static NoAnulable cambio() {
        return new NoAnulable(CodigoError.de(28, 15), "La orden cambio mientras se anulaba: volve a mirarla.");
    }

    /** Lo que deja el primer paso: o la salida final, o a que proveedor hay que pedirle la cancelacion. */
    private record Paso(Salida salida, UUID proveedorId) {}

    private record Cierre(Salida salida, NoAnulable rechazo) {}

    /** {@code estado}: CANCELADA, o ANULACION_PENDIENTE mientras el proveedor no confirme (202). */
    public record Salida(UUID ordenId, UUID entregaId, String estado, boolean esNueva) {}

    /** 404 · AP-CU28-05: la orden no existe (o la politica de fila no la muestra). */
    public static class OrdenNoEncontrada extends ErrorDeNegocio {
        private static final long serialVersionUID = 1L;

        public OrdenNoEncontrada(UUID ordenId) {
            super(CodigoError.de(28, 5), "Esa orden no existe.");
        }
    }

    /** 409 · AP-CU28-15 no esta RETENIDA · AP-CU28-16 pago informado · AP-CU28-21 el proveedor no cancela. */
    public static class NoAnulable extends ErrorDeNegocio {
        private static final long serialVersionUID = 1L;

        public NoAnulable(CodigoError codigo, String mensaje) {
            super(codigo, mensaje);
        }
    }
}
