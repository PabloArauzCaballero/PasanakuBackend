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
        String motivo = porQue + " (" + expediente.codigoExpediente() + ")";
        gestion.restriccionesNacidasDe(dsl, expediente.id()).stream()
                .filter(id -> gestion.levantar(dsl, id, ctx.usuarioId(), motivo, ahora))
                .forEach(id -> outbox.emitir(
                        dsl,
                        new EventoDominio(
                                "garantia.restriccion_levantada",
                                "lista_restriccion_interna",
                                id,
                                Map.of(
                                        "motivo",
                                        motivo,
                                        "levantadaPor",
                                        ctx.usuarioId().toString()),
                                UUID.fromString(ctx.traza().id()))));
    }
}
