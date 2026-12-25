package bo.aportaya.garantia.aplicacion;

import bo.aportaya.garantia.infraestructura.ExpedienteRepositorio.Expediente;
import bo.aportaya.garantia.infraestructura.GestionRepositorio;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;
import org.jooq.DSLContext;

/**
 * Darle la razon a la persona levanta toda restriccion que nacio de ese expediente, en la misma transaccion: si no, el caso
 * queda cerrado a su favor y ella sigue castigada. Deja quien, cuando y por que (R-GAR-05), y su evento.
 */
final class RestriccionDelExpediente {

    private final GestionRepositorio gestion = new GestionRepositorio();
    private final Outbox outbox;

    RestriccionDelExpediente(Outbox outbox) {
        this.outbox = outbox;
    }

    void levantar(DSLContext dsl, Expediente expediente, String porQue, ContextoSesion ctx, OffsetDateTime ahora) {
        gestion.restriccionesNacidasDe(dsl, expediente.id())
                .forEach(id -> levantar(dsl, id, ctx.usuarioId(), motivo(porQue, expediente), ctx, ahora));
    }

    /**
     * R-GAR-22 · se puso con el plazo frenado, antes de que se supiera aca. La levanta el sistema, sin nombre de nadie, y
     * solo las puestas desde el freno: las anteriores tuvieron su propio plazo.
     */
    void levantarPorFreno(
            DSLContext dsl, Expediente expediente, OffsetDateTime desde, ContextoSesion ctx, OffsetDateTime ahora) {
        String motivo = motivo("R-GAR-22: el plazo de la persona estaba frenado", expediente);
        gestion.restriccionesNacidasDe(dsl, expediente.id(), desde)
                .forEach(id -> levantar(dsl, id, null, motivo, ctx, ahora));
    }

    private static String motivo(String porQue, Expediente expediente) {
        return porQue + " (" + expediente.codigoExpediente() + ")";
    }

    private void levantar(
            DSLContext dsl, UUID id, UUID quien, String motivo, ContextoSesion ctx, OffsetDateTime ahora) {
        if (!gestion.levantar(dsl, id, quien, motivo, ahora)) {
            return;
        }
        outbox.emitir(
                dsl,
                new EventoDominio(
                        "garantia.restriccion_levantada",
                        "lista_restriccion_interna",
                        id,
                        Map.of("motivo", motivo, "levantadaPor", quien == null ? "SISTEMA" : quien.toString()),
                        UUID.fromString(ctx.traza().id())));
    }
}
