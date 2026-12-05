package bo.aportaya.conversaciones.aplicacion.chat;

import bo.aportaya.conversaciones.aplicacion.chat.AccesoPorBase.Participacion;
import bo.aportaya.conversaciones.aplicacion.chat.Vistas.VistaConversacion;
import bo.aportaya.conversaciones.aplicacion.chat.Vistas.VistaPreferencias;
import bo.aportaya.conversaciones.dominio.chat.ErroresDelChat;
import bo.aportaya.conversaciones.dominio.chat.Silencio;
import bo.aportaya.conversaciones.infraestructura.chat.ConversacionRepositorio;
import bo.aportaya.conversaciones.infraestructura.chat.ParticipanteRepositorio;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.util.Map;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;

/**
 * CU-156 · Bloquear, silenciar y apagar el visto. Cada lado bloquea y levanta SOLO su bloqueo (AP-CU156-01); bloquear
 * impide enviar y reaccionar a los dos lados y el historial sigue visible. El visto es reciproco (C3): si cualquiera lo
 * apago, nadie ve cuando lee el otro ({@link ArmadoDeVistas}).
 */
@Service
public class CU156BloqueoYPreferencias {

    private final TransaccionDelChat tx;
    private final AccesoPorBase acceso;
    private final ConversacionRepositorio conversaciones;
    private final ParticipanteRepositorio participantes;
    private final FeedDeLaConversacion feed;
    private final ArmadoDeVistas vistas;

    public CU156BloqueoYPreferencias(
            TransaccionDelChat tx,
            AccesoPorBase acceso,
            ConversacionRepositorio conversaciones,
            ParticipanteRepositorio participantes,
            FeedDeLaConversacion feed,
            ArmadoDeVistas vistas) {
        this.tx = tx;
        this.acceso = acceso;
        this.conversaciones = conversaciones;
        this.participantes = participantes;
        this.feed = feed;
        this.vistas = vistas;
    }

    /** Idempotente: bloquear lo ya bloqueado por la persona es 200 sin evento. */
    public VistaConversacion bloquear(UUID conversacionId, ContextoSesion ctx) {
        return tx.ejecutar(ctx, dsl -> {
            var p = acceso.exigirBloqueando(dsl, ctx.usuarioId(), conversacionId);
            if (conversaciones.marcarBloqueo(dsl, conversacionId, p.lado(), tx.ahora())) {
                avisar(dsl, p, "BLOQUEADA", ctx);
            }
            return releer(dsl, p, ctx);
        });
    }

    /** Levanta el bloqueo propio; el del otro lado es 409 AP-CU156-01 y sigue bloqueada. */
    public VistaConversacion desbloquear(UUID conversacionId, ContextoSesion ctx) {
        return tx.ejecutar(ctx, dsl -> {
            var p = acceso.exigirBloqueando(dsl, ctx.usuarioId(), conversacionId);
            if (conversaciones.levantarBloqueo(dsl, conversacionId, p.lado())) {
                avisar(dsl, p, "DESBLOQUEADA", ctx);
            } else if (p.conversacion().bloqueadaPor(p.lado().otro())) {
                throw ErroresDelChat.bloqueoDelOtroLado();
            }
            return releer(dsl, p, ctx);
        });
    }

    /** Silencio y visto de la persona en esta conversacion. Los nulos no cambian ese campo. */
    public VistaPreferencias preferencias(
            UUID conversacionId, String silencio, Boolean vistoDesactivado, ContextoSesion ctx) {
        Silencio elegido = silencio == null ? null : Silencio.de(silencio);
        UUID actor = ctx.usuarioId();
        return tx.ejecutar(ctx, dsl -> {
            var p = acceso.exigir(dsl, actor, conversacionId);
            var ahora = tx.ahora();
            participantes.asegurar(dsl, conversacionId, actor, p.lado(), ahora);
            participantes.cambiarPreferencias(
                    dsl,
                    conversacionId,
                    actor,
                    elegido != null,
                    elegido == null ? null : elegido.hasta(ahora).orElse(null),
                    vistoDesactivado,
                    ahora);
            return vistas.conversacion(dsl, p, actor, null, ahora, false).silencio();
        });
    }

    public boolean vistoGlobalApagado(ContextoSesion ctx) {
        return tx.ejecutar(ctx, dsl -> participantes.vistoGlobalApagado(dsl, ctx.usuarioId()));
    }

    public boolean apagarVistoGlobal(boolean apagado, ContextoSesion ctx) {
        return tx.ejecutar(ctx, dsl -> {
            participantes.fijarVistoGlobal(dsl, ctx.usuarioId(), apagado, tx.ahora());
            return participantes.vistoGlobalApagado(dsl, ctx.usuarioId());
        });
    }

    private void avisar(DSLContext dsl, Participacion p, String bloqueo, ContextoSesion ctx) {
        feed.cambio(
                dsl,
                p.conversacion(),
                "CONVERSACION_ACTUALIZADA",
                null,
                Map.of("bloqueo", bloqueo, "lado", p.lado().name()),
                tx.ahora(),
                TransaccionDelChat.correlacion(ctx));
    }

    private VistaConversacion releer(DSLContext dsl, Participacion p, ContextoSesion ctx) {
        var fresca =
                new Participacion(conversaciones.ver(dsl, p.conversacion().id()).orElseThrow(), p.lado());
        return vistas.conversacion(dsl, fresca, ctx.usuarioId(), null, tx.ahora(), false);
    }
}
