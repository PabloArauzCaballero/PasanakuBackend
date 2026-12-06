package bo.aportaya.conversaciones.aplicacion.chat;

import bo.aportaya.conversaciones.dominio.chat.ErroresDelChat;
import bo.aportaya.conversaciones.dominio.chat.MensajeDelChat;
import bo.aportaya.conversaciones.infraestructura.chat.MensajeRepositorio;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * CU-157 · Borrar un mensaje. PARA_MI: una fila en {@code mensaje_oculto}, sin evento al otro lado. PARA_TODOS: solo
 * el autor, dentro de la ventana (D16, 1 h configurable) y sin denuncia abierta; la precondicion completa va en el
 * UPDATE. El contenido se CONSERVA para disputas (R-CHT-01): borrar para todos no lo vacia, solo deja de mostrarse.
 */
@Service
public class CU157BorrarMensaje {

    private final TransaccionDelChat tx;
    private final AccesoPorBase acceso;
    private final MensajeRepositorio mensajes;
    private final FeedDeLaConversacion feed;
    private final Duration ventana;

    public CU157BorrarMensaje(
            TransaccionDelChat tx,
            AccesoPorBase acceso,
            MensajeRepositorio mensajes,
            FeedDeLaConversacion feed,
            @Value("${aportaya.conversaciones.ventana-borrado-para-todos}") Duration ventana) {
        this.tx = tx;
        this.acceso = acceso;
        this.mensajes = mensajes;
        this.feed = feed;
        this.ventana = ventana;
    }

    public void borrar(UUID conversacionId, UUID mensajeId, String alcance, ContextoSesion ctx) {
        UUID actor = ctx.usuarioId();
        tx.ejecutar(ctx, dsl -> {
            if (!"PARA_TODOS".equals(alcance)) {
                acceso.exigir(dsl, actor, conversacionId);
                mensajes.ver(dsl, conversacionId, mensajeId).orElseThrow(ErroresDelChat::noEncontrado);
                mensajes.ocultar(dsl, mensajeId, actor, tx.ahora());
                return null;
            }
            var p = acceso.exigirBloqueando(dsl, actor, conversacionId);
            MensajeDelChat m = mensajes.ver(dsl, conversacionId, mensajeId).orElseThrow(ErroresDelChat::noEncontrado);
            if (!m.autorId().equals(actor) || "SISTEMA".equals(m.tipo())) {
                throw ErroresDelChat.soloElAutor();
            }
            if (m.borradoParaTodosEn() != null || "RETIRADO".equals(m.estadoModeracion())) {
                return null;
            }
            if ("EN_REVISION".equals(m.estadoModeracion())) {
                throw ErroresDelChat.enRevision();
            }
            var ahora = tx.ahora();
            if (!mensajes.borrarParaTodos(dsl, mensajeId, actor, ahora.minus(ventana), ahora)) {
                throw ErroresDelChat.fueraDeLaVentana();
            }
            feed.cambio(
                    dsl,
                    p.conversacion(),
                    "MENSAJE_BORRADO",
                    mensajeId,
                    Map.of("lado", p.lado().name()),
                    ahora,
                    TransaccionDelChat.correlacion(ctx));
            return null;
        });
    }
}
