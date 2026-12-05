package bo.aportaya.conversaciones.aplicacion.chat;

import bo.aportaya.conversaciones.aplicacion.chat.Vistas.VistaMensaje;
import bo.aportaya.conversaciones.dominio.chat.ErroresDelChat;
import bo.aportaya.conversaciones.dominio.chat.MensajeDelChat;
import bo.aportaya.conversaciones.infraestructura.chat.MensajeRepositorio;
import bo.aportaya.conversaciones.infraestructura.chat.ReaccionRepositorio;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;

/**
 * CU-154 · Reaccionar a un mensaje: una reaccion por persona y mensaje (R-CHT-03, la unicidad de la base). Poner o
 * cambiar emite REACCION con version nueva; poner la MISMA otra vez, o quitar una que no existe, no emite nada.
 */
@Service
public class CU154Reaccionar {

    private final TransaccionDelChat tx;
    private final AccesoPorBase acceso;
    private final MensajeRepositorio mensajes;
    private final ReaccionRepositorio reacciones;
    private final FeedDeLaConversacion feed;
    private final ArmadoDeVistas vistas;

    public CU154Reaccionar(
            TransaccionDelChat tx,
            AccesoPorBase acceso,
            MensajeRepositorio mensajes,
            ReaccionRepositorio reacciones,
            FeedDeLaConversacion feed,
            ArmadoDeVistas vistas) {
        this.tx = tx;
        this.acceso = acceso;
        this.mensajes = mensajes;
        this.reacciones = reacciones;
        this.feed = feed;
        this.vistas = vistas;
    }

    public VistaMensaje reaccionar(UUID conversacionId, UUID mensajeId, String reaccion, ContextoSesion ctx) {
        UUID actor = ctx.usuarioId();
        return tx.ejecutar(ctx, dsl -> {
            var p = acceso.exigirBloqueando(dsl, actor, conversacionId);
            MensajeDelChat m = reaccionable(dsl, conversacionId, mensajeId);
            if (p.conversacion().bloqueada()) {
                throw ErroresDelChat.bloqueadaParaReaccionar();
            }
            Optional<String> anterior = reacciones.poner(dsl, mensajeId, actor, reaccion, tx.ahora());
            if (!anterior.map(reaccion::equals).orElse(false)) {
                feed.cambio(
                        dsl,
                        p.conversacion(),
                        "REACCION",
                        mensajeId,
                        datos(reaccion, p.lado().name()),
                        tx.ahora(),
                        TransaccionDelChat.correlacion(ctx));
            }
            return vistas.mensaje(dsl, p, actor, m, false);
        });
    }

    /** Idempotente: sin reaccion propia, 204 y ningun evento (CU-154 3a). */
    public void quitar(UUID conversacionId, UUID mensajeId, ContextoSesion ctx) {
        UUID actor = ctx.usuarioId();
        tx.ejecutar(ctx, dsl -> {
            var p = acceso.exigirBloqueando(dsl, actor, conversacionId);
            mensajes.ver(dsl, conversacionId, mensajeId).orElseThrow(ErroresDelChat::noEncontrado);
            if (reacciones.quitar(dsl, mensajeId, actor)) {
                feed.cambio(
                        dsl,
                        p.conversacion(),
                        "REACCION",
                        mensajeId,
                        datos(null, p.lado().name()),
                        tx.ahora(),
                        TransaccionDelChat.correlacion(ctx));
            }
            return null;
        });
    }

    private MensajeDelChat reaccionable(DSLContext dsl, UUID conversacionId, UUID mensajeId) {
        var m = mensajes.ver(dsl, conversacionId, mensajeId).orElseThrow(ErroresDelChat::noEncontrado);
        if (!m.reaccionable()) {
            throw ErroresDelChat.noReaccionable();
        }
        return m;
    }

    /** {@code reaccion: null} = la quito (contrato del feed); el lado, nunca la persona. */
    private static Map<String, Object> datos(String reaccion, String lado) {
        Map<String, Object> d = new HashMap<>();
        d.put("reaccion", reaccion);
        d.put("lado", lado);
        return d;
    }
}
