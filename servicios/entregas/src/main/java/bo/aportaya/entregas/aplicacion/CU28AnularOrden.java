package bo.aportaya.entregas.aplicacion;

import bo.aportaya.entregas.infraestructura.DesembolsoRepositorio;
import bo.aportaya.entregas.infraestructura.RetencionDeOrdenRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-28 · R10-18 · anular una orden de desembolso RETENIDA para que la entrega vuelva a admitir una orden.
 *
 * <p>Sin este camino, una orden retenida (la cuenta destino dejo de estar apta con la orden en vuelo) trababa la
 * entrega para siempre: el indice de orden viva no deja emitir otra. Anular es un acto de OPERADOR, con permiso
 * ENTREGA_EJECUTAR (la pagina), segundo factor atado a la orden ({@link ExigenciaDeStepUp.Acto#ANULAR_DESEMBOLSO}) y
 * cuatro ojos: no la anula quien la emitio (R-SEG-04, tambien en la base). Solo se anula una RETENIDA sin pago
 * informado: si el proveedor dijo que pago, la plata salio, y anular habilitaria un segundo pago; eso se resuelve por la
 * incidencia (recupero). No hay asiento que revertir: el asiento de un desembolso solo viaja al acreditarse.
 *
 * <p>Idempotente por estado: repetir la anulacion que ya hizo la misma persona devuelve la orden anulada sin cambiar
 * nada ({@code esNueva = false}). La anulacion no le avisa al proveedor (no hay integracion, P-14): una respuesta
 * tardia de pago sobre una CANCELADA no acredita y abre una incidencia CRITICA ({@link RetencionEnVuelo}).
 */
@Service
public class CU28AnularOrden {

    private static final org.slf4j.Logger BITACORA = org.slf4j.LoggerFactory.getLogger(CU28AnularOrden.class);
    static final int MOTIVO_MINIMO = 10;
    static final int MOTIVO_MAXIMO = 300;

    private final Datos datos;
    private final DesembolsoRepositorio desembolsos;
    private final RetencionDeOrdenRepositorio retenciones;
    private final ExigenciaDeStepUp stepUp;
    private final Reloj reloj;

    public CU28AnularOrden(
            Datos datos,
            DesembolsoRepositorio desembolsos,
            RetencionDeOrdenRepositorio retenciones,
            ExigenciaDeStepUp stepUp,
            Reloj reloj) {
        this.datos = datos;
        this.desembolsos = desembolsos;
        this.retenciones = retenciones;
        this.stepUp = stepUp;
        this.reloj = reloj;
    }

    @Transactional
    public Salida anular(UUID ordenId, String motivo, String evidenciaMfa, ContextoSesion ctx) {
        ActoDeOperador.exigir(ctx, CodigoError.de(28, 14)); // antes de la base, como emitir
        String limpio = motivo == null ? "" : motivo.strip();
        if (limpio.length() < MOTIVO_MINIMO || limpio.length() > MOTIVO_MAXIMO) {
            throw new ErrorDeNegocio(
                    CodigoError.de(28, 18),
                    "Explica por que se anula la orden (entre " + MOTIVO_MINIMO + " y " + MOTIVO_MAXIMO
                            + " caracteres).");
        }
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);

        return datos.conContexto(ctx, dsl -> {
            var orden = desembolsos.bloquear(dsl, ordenId).orElseThrow(() -> new OrdenNoEncontrada(ordenId));
            if ("CANCELADA".equals(orden.estado())
                    && retenciones
                            .anuladaPor(dsl, ordenId)
                            .filter(ctx.usuarioId()::equals)
                            .isPresent()) {
                return new Salida(orden.id(), orden.entregaId(), "CANCELADA", false);
            }
            if (!"RETENIDA".equals(orden.estado())) {
                throw new NoAnulable(
                        CodigoError.de(28, 15),
                        "Solo se anula una orden RETENIDA; esta orden esta " + orden.estado() + ".");
            }
            if (retenciones.pagoInformado(dsl, ordenId).isPresent()) {
                throw new NoAnulable(
                        CodigoError.de(28, 16),
                        "El proveedor informo que esta orden se pago: no se anula (habilitaria un segundo pago)."
                                + " Se resuelve por la incidencia abierta.");
            }
            if (retenciones
                    .ejecutorDe(dsl, orden.entregaId())
                    .filter(ctx.usuarioId()::equals)
                    .isPresent()) {
                throw new ErrorDeNegocio(
                        CodigoError.de(28, 17), "Quien emitio la orden no la anula: la anula otro operador.");
            }
            stepUp.exigir(
                    dsl,
                    ctx,
                    orden.entregaId(),
                    orden.monto(),
                    evidenciaMfa,
                    ExigenciaDeStepUp.Acto.ANULAR_DESEMBOLSO,
                    ahora);
            if (!retenciones.anular(dsl, ordenId, ctx.usuarioId(), limpio, ahora)) {
                throw new NoAnulable(CodigoError.de(28, 15), "La orden cambio mientras se anulaba: volve a mirarla.");
            }
            retenciones.resolverIncidencias(
                    dsl, orden.entregaId(), "R10-18: orden " + ordenId + " anulada por un operador: " + limpio, ahora);
            BITACORA.info("CU-28 · Orden de desembolso anulada: orden={}, entrega={}", ordenId, orden.entregaId());
            return new Salida(orden.id(), orden.entregaId(), "CANCELADA", true);
        });
    }

    public record Salida(UUID ordenId, UUID entregaId, String estado, boolean esNueva) {}

    /** 404 · AP-CU28-05: la orden no existe (o la politica de fila no la muestra). */
    public static class OrdenNoEncontrada extends ErrorDeNegocio {
        private static final long serialVersionUID = 1L;

        public OrdenNoEncontrada(UUID ordenId) {
            super(CodigoError.de(28, 5), "Esa orden no existe.");
        }
    }

    /** 409 · AP-CU28-15 no esta RETENIDA · AP-CU28-16 el proveedor informo el pago. */
    public static class NoAnulable extends ErrorDeNegocio {
        private static final long serialVersionUID = 1L;

        public NoAnulable(CodigoError codigo, String mensaje) {
            super(codigo, mensaje);
        }
    }
}
