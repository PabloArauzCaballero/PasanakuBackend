package bo.aportaya.entregas.aplicacion;

import bo.aportaya.entregas.dominio.AsientoDeEntrega;
import bo.aportaya.entregas.infraestructura.DesembolsoRepositorio.Orden;
import bo.aportaya.entregas.infraestructura.EntregaRepositorio.Entrega;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;

/**
 * Lo que se avisa cuando el banco devuelve la plata de una orden. Son tres hechos con destinos distintos, y no uno solo, porque
 * no siempre ocurren los tres: si la devolucion llego antes que la confirmacion, nada se habia dado por entregado ni asentado.
 *
 * <ul>
 *   <li>{@code entregas.desembolso_devuelto}: siempre. Para avisarle a la persona. Lleva el motivo en un codigo nuestro, nunca el
 *       texto del banco.
 *   <li>{@code entregas.turno_devuelto}: solo si estaba acreditada. Deshace {@code entregas.turno_entregado}.
 *   <li>{@code entregas.entrega_reversada}: solo si estaba acreditada. El asiento inverso; el sufijo {@code _reversada} es el que
 *       el mayor reconoce para escribir un contra-asiento.
 * </ul>
 */
final class EventosDeLaDevolucion {

    static final String DEVUELTO = "entregas.desembolso_devuelto";
    static final String TURNO = "entregas.turno_devuelto";
    static final String REVERSADA = "entregas.entrega_reversada";

    private EventosDeLaDevolucion() {}

    static void devuelto(
            DSLContext dsl,
            Outbox outbox,
            Orden orden,
            Entrega entrega,
            Optional<UUID> beneficiario,
            String motivo,
            OffsetDateTime ahora,
            UUID traza) {
        // Sin beneficiario conocido viaja vacio: no se avisa a nadie en vez de adivinar.
        String usuarioId = beneficiario.map(UUID::toString).orElse("");
        outbox.emitir(
                dsl,
                new EventoDominio(
                        DEVUELTO,
                        "orden_desembolso",
                        orden.id(),
                        Map.of(
                                "claveIdempotencia", operacion(orden),
                                "ordenId", orden.id().toString(),
                                "entregaId", orden.entregaId().toString(),
                                "grupoId", entrega.grupoId().toString(),
                                "usuarioId", usuarioId,
                                "monto", orden.monto().toString(),
                                "moneda", orden.monto().moneda().name(),
                                "motivo", motivo,
                                "devueltoEn", ahora.toString()),
                        traza));
    }

    static void deshacerLaEntrega(
            DSLContext dsl,
            Outbox outbox,
            Orden orden,
            Entrega entrega,
            AsientoDeEntrega asiento,
            int numeroDePago,
            OffsetDateTime ahora,
            UUID traza) {
        outbox.emitir(
                dsl,
                new EventoDominio(
                        REVERSADA,
                        "orden_desembolso",
                        orden.id(),
                        Map.of(
                                "claveIdempotencia", operacion(orden),
                                "ordenId", orden.id().toString(),
                                "entregaId", orden.entregaId().toString(),
                                "grupoId", entrega.grupoId().toString(),
                                "numeroDePago", numeroDePago,
                                "asiento", asiento.inverso()),
                        traza));
        outbox.emitir(
                dsl,
                new EventoDominio(
                        TURNO,
                        "entrega_fondo",
                        entrega.id(),
                        Map.of(
                                "claveIdempotencia", operacion(orden),
                                "ordenId", orden.id().toString(),
                                "entregaId", entrega.id().toString(),
                                "grupoId", entrega.grupoId().toString(),
                                "periodoId", entrega.periodoId().toString(),
                                "turnoId", entrega.turnoId().toString(),
                                "devueltoEn", ahora.toString()),
                        traza));
    }

    /** Una orden se devuelve una sola vez: su identificador alcanza. */
    private static String operacion(Orden orden) {
        return "devolucion:" + orden.id();
    }
}
