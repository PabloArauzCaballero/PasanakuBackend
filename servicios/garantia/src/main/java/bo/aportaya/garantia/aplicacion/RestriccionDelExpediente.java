package bo.aportaya.garantia.aplicacion;

import bo.aportaya.garantia.infraestructura.ExpedienteRepositorio;
import bo.aportaya.garantia.infraestructura.ExpedienteRepositorio.Expediente;
import bo.aportaya.garantia.infraestructura.GestionRepositorio;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jooq.DSLContext;

/**
 * Darle la razon a la persona levanta toda restriccion que nacio de ese expediente, en la misma transaccion: si no, el caso
 * queda cerrado a su favor y ella sigue castigada. Deja quien, cuando y por que (R-GAR-05), y su evento.
 */
final class RestriccionDelExpediente {

    private final GestionRepositorio gestion = new GestionRepositorio();
    private final ExpedienteRepositorio expedientes = new ExpedienteRepositorio();
    private final Outbox outbox;

    RestriccionDelExpediente(Outbox outbox) {
        this.outbox = outbox;
    }

    void levantar(DSLContext dsl, Expediente expediente, String porQue, ContextoSesion ctx, OffsetDateTime ahora) {
        gestion.restriccionesNacidasDe(dsl, expediente.id())
                .forEach(id -> levantar(dsl, id, expediente, ctx.usuarioId(), motivo(porQue, expediente), ctx, ahora));
    }

    /**
     * R-GAR-21 · la constancia que acaba de entrar deja abierto el plazo: nadie queda restringido por algo que todavia puede
     * responder. Alcanza a las de antes de la regla, que nunca tuvieron aviso.
     */
    void levantarPorPlazoAbierto(DSLContext dsl, Expediente expediente, ContextoSesion ctx, OffsetDateTime ahora) {
        String motivo = motivo("R-GAR-21: la persona todavia puede responder", expediente);
        delSistema(dsl, expediente, gestion.restriccionesNacidasDe(dsl, expediente.id()), motivo, ctx, ahora);
    }

    /**
     * R-GAR-22 · se puso con el plazo frenado, antes de que se supiera aca. La levanta el sistema, sin nombre de nadie, y
     * solo las puestas desde el freno: las anteriores tuvieron su propio plazo.
     */
    void levantarPorFreno(
            DSLContext dsl, Expediente expediente, OffsetDateTime desde, ContextoSesion ctx, OffsetDateTime ahora) {
        String motivo = motivo("R-GAR-22: el plazo de la persona estaba frenado", expediente);
        delSistema(dsl, expediente, gestion.restriccionesNacidasDe(dsl, expediente.id(), desde), motivo, ctx, ahora);
    }

    /** Sin nombre de nadie, y con su linea en el historial del expediente: el imputado y Cumplimiento la leen ahi. */
    private void delSistema(
            DSLContext dsl,
            Expediente expediente,
            List<UUID> cuales,
            String motivo,
            ContextoSesion ctx,
            OffsetDateTime ahora) {
        if (cuales.isEmpty()) {
            return;
        }
        cuales.forEach(id -> levantar(dsl, id, expediente, null, motivo, ctx, ahora));
        String estado = expedientes.estadoCorriente(dsl, expediente.id());
        expedientes.registrarTransicion(
                dsl, expediente.id(), estado, estado, "Se levanto la restriccion. " + motivo, null, null, true, ahora);
    }

    private static String motivo(String porQue, Expediente expediente) {
        return porQue + " (" + expediente.codigoExpediente() + ")";
    }

    private void levantar(
            DSLContext dsl,
            UUID id,
            Expediente expediente,
            UUID quien,
            String motivo,
            ContextoSesion ctx,
            OffsetDateTime ahora) {
        if (!gestion.levantar(dsl, id, quien, motivo, ahora)) {
            return;
        }
        outbox.emitir(
                dsl,
                new EventoDominio(
                        "garantia.restriccion_levantada",
                        "lista_restriccion_interna",
                        id,
                        Map.of(
                                "restriccionId",
                                id.toString(),
                                "usuarioId",
                                expediente.usuarioId().toString(),
                                "motivo",
                                motivo,
                                "levantadaPor",
                                quien == null ? "SISTEMA" : quien.toString()),
                        UUID.fromString(ctx.traza().id())));
    }
}
