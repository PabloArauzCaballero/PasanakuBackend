package bo.aportaya.conversaciones.aplicacion.chat;

import bo.aportaya.conversaciones.aplicacion.EnvioDeMensajes;
import bo.aportaya.conversaciones.aplicacion.chat.AccesoPorBase.Participacion;
import bo.aportaya.conversaciones.aplicacion.chat.Vistas.PaginaDeMensajes;
import bo.aportaya.conversaciones.aplicacion.chat.Vistas.VistaMensaje;
import bo.aportaya.conversaciones.dominio.chat.ContenidoDeMensaje;
import bo.aportaya.conversaciones.dominio.chat.ErroresDelChat;
import bo.aportaya.conversaciones.dominio.chat.MensajeDelChat;
import bo.aportaya.conversaciones.infraestructura.chat.AdjuntoRepositorio;
import bo.aportaya.conversaciones.infraestructura.chat.MensajeRepositorio;
import bo.aportaya.conversaciones.infraestructura.chat.ParticipanteRepositorio;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import java.util.Map;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.exception.IntegrityConstraintViolationException;
import org.slf4j.MDC;
import org.springframework.stereotype.Service;

/**
 * CU-152 · Enviar un mensaje y listar los de una conversacion. Implementa el puerto congelado {@link EnvioDeMensajes}
 * que tambien usa el marco {@code enviar} del WebSocket (lote L2).
 *
 * <p>Una transaccion: la conversacion bloqueada ({@code FOR UPDATE}), la busqueda de (autor, idCliente) para el
 * reintento (devuelve el MISMO mensaje), y si es nuevo, secuencia y version +1, el mensaje, el adjunto atado, el evento
 * MENSAJE_NUEVO y los eventos de outbox. Nada del contenido se registra en logs (regla 90.2.1).
 */
@Service
public class CU152EnviarMensaje implements EnvioDeMensajes {

    private static final String UNICO_AUTOR_ID_CLIENTE = "uq_mensaje_chat_autor_id_id_cliente";

    private final TransaccionDelChat tx;
    private final AccesoPorBase acceso;
    private final MensajeRepositorio mensajes;
    private final AdjuntoRepositorio adjuntos;
    private final ParticipanteRepositorio participantes;
    private final FeedDeLaConversacion feed;
    private final LimiteDeEnvio limite;
    private final ArmadoDeVistas vistas;

    public CU152EnviarMensaje(
            TransaccionDelChat tx,
            AccesoPorBase acceso,
            MensajeRepositorio mensajes,
            AdjuntoRepositorio adjuntos,
            ParticipanteRepositorio participantes,
            FeedDeLaConversacion feed,
            LimiteDeEnvio limite,
            ArmadoDeVistas vistas) {
        this.tx = tx;
        this.acceso = acceso;
        this.mensajes = mensajes;
        this.adjuntos = adjuntos;
        this.participantes = participantes;
        this.feed = feed;
        this.limite = limite;
        this.vistas = vistas;
    }

    /** El puerto del WebSocket: la identidad ya la resolvio el boleto; la traza es la del marco si la hay. */
    @Override
    public MensajeGuardado enviar(UUID actor, UUID conversacionId, MensajeAEnviar m) {
        String traza =
                Traza.canonico(MDC.get("trazaId")).orElse(UUID.randomUUID().toString());
        var v = enviarComo(conversacionId, m, ContextoSesion.de(actor, "PARTICIPANTE", new Traza(traza)));
        return new MensajeGuardado(v.mensajeId(), v.secuencia(), v.version(), v.repetido());
    }

    /** La ruta REST: devuelve el mensaje visto por quien lo envio. */
    public VistaMensaje enviarComo(UUID conversacionId, MensajeAEnviar m, ContextoSesion ctx) {
        if (m.idCliente() == null) {
            throw ErroresDelChat.contenidoIncoherente("falta el idCliente");
        }
        var contenido = ContenidoDeMensaje.validar(
                m.tipo(), m.texto(), m.adjuntoId(), m.latitud(), m.longitud(), m.etiquetaUbicacion());
        UUID actor = ctx.usuarioId();
        try {
            return enviarEnTransaccion(conversacionId, m, contenido, actor, ctx);
        } catch (IntegrityConstraintViolationException e) {
            // Defensa: el candado por persona ya serializa este caso; si igual llega la violacion del UNIQUE
            // (autor, id_cliente), es el mismo desenlace que el reintento en otra conversacion (R0 H-7).
            if (String.valueOf(e.getMessage()).contains(UNICO_AUTOR_ID_CLIENTE)) {
                throw ErroresDelChat.idClienteDeOtroMensaje();
            }
            throw e;
        }
    }

    private VistaMensaje enviarEnTransaccion(
            UUID conversacionId, MensajeAEnviar m, ContenidoDeMensaje contenido, UUID actor, ContextoSesion ctx) {
        return tx.ejecutar(ctx, dsl -> {
            var ahora = tx.ahora();
            Participacion p = acceso.exigirBloqueando(dsl, actor, conversacionId);
            // El idCliente es unico por persona, no por conversacion: el candado de la persona (tomado DESPUES del de
            // la
            // conversacion, el orden de LimiteDeEnvio) hace que esta busqueda vea lo que otra conversacion acaba de
            // guardar con el mismo idCliente (R0 H-7).
            limite.serializarMensajes(dsl, actor);
            var previo = mensajes.porAutorYIdCliente(dsl, actor, m.idCliente());
            if (previo.isPresent()) {
                return repetido(dsl, p, actor, previo.get(), conversacionId);
            }
            if (p.conversacion().bloqueada()) {
                throw ErroresDelChat.bloqueada();
            }
            limite.exigirMensaje(dsl, actor, ahora);
            if (contenido.conAdjunto()) {
                exigirAdjunto(dsl, conversacionId, actor, contenido);
            }
            participantes.asegurar(dsl, conversacionId, actor, p.lado(), ahora);
            MensajeDelChat nuevo = feed.mensajeNuevo(
                    dsl,
                    p,
                    actor,
                    m.idCliente(),
                    contenido,
                    Map.of(
                            "secuencia",
                            p.conversacion().ultimaSecuencia() + 1,
                            "lado",
                            p.lado().name()),
                    ahora,
                    TransaccionDelChat.correlacion(ctx));
            return vistas.mensaje(dsl, p, actor, nuevo, false);
        });
    }

    /** CU-152 4: por secuencia; {@code antes} y {@code despues} juntos es 400. */
    public PaginaDeMensajes listar(UUID conversacionId, Long antes, Long despues, int cuantos, ContextoSesion ctx) {
        if (antes != null && despues != null) {
            throw new ErroresDelChat.ConsultaInvalida("antesDeSecuencia y despuesDeSecuencia no van juntos.");
        }
        return tx.ejecutar(ctx, dsl -> {
            Participacion p = acceso.exigir(dsl, ctx.usuarioId(), conversacionId);
            var lista = mensajes.pagina(dsl, conversacionId, ctx.usuarioId(), antes, despues, cuantos);
            boolean anteriores = !lista.isEmpty()
                    && mensajes.hayAntesDe(dsl, conversacionId, lista.getFirst().secuencia());
            boolean posteriores = lista.isEmpty()
                    ? despues != null && despues < p.conversacion().ultimaSecuencia()
                    : lista.getLast().secuencia() < p.conversacion().ultimaSecuencia();
            return new PaginaDeMensajes(vistas.mensajes(dsl, p, ctx.usuarioId(), lista), anteriores, posteriores);
        });
    }

    /** R-CHT-05 y 2c: PENDIENTE, de esta conversacion y de quien envia; y del tipo que el mensaje dice. */
    private void exigirAdjunto(DSLContext dsl, UUID conversacionId, UUID actor, ContenidoDeMensaje contenido) {
        var a = adjuntos.ver(dsl, conversacionId, contenido.adjuntoId())
                .filter(x -> "PENDIENTE".equals(x.estado()) && x.subidoPor().equals(actor))
                .orElseThrow(ErroresDelChat::adjuntoNoDisponible);
        boolean audio = a.tipoDetectado().startsWith("audio/");
        if (audio != "AUDIO".equals(contenido.tipo())) {
            throw ErroresDelChat.contenidoIncoherente("el adjunto no coincide con el tipo del mensaje");
        }
    }

    private VistaMensaje repetido(
            DSLContext dsl, Participacion p, UUID actor, MensajeDelChat previo, UUID conversacionId) {
        if (!previo.conversacionId().equals(conversacionId)) {
            throw ErroresDelChat.idClienteDeOtroMensaje();
        }
        return vistas.mensaje(dsl, p, actor, previo, true);
    }
}
