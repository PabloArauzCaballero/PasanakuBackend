package bo.aportaya.conversaciones.aplicacion.chat;

import bo.aportaya.conversaciones.aplicacion.chat.AccesoPorBase.Participacion;
import bo.aportaya.conversaciones.dominio.Lado;
import bo.aportaya.conversaciones.dominio.chat.ContenidoDeMensaje;
import bo.aportaya.conversaciones.dominio.chat.ConversacionDelChat;
import bo.aportaya.conversaciones.dominio.chat.ErroresDelChat;
import bo.aportaya.conversaciones.dominio.chat.MensajeDelChat;
import bo.aportaya.conversaciones.infraestructura.chat.AdjuntoRepositorio;
import bo.aportaya.conversaciones.infraestructura.chat.ConversacionRepositorio;
import bo.aportaya.conversaciones.infraestructura.chat.EventosDelChat;
import bo.aportaya.conversaciones.infraestructura.chat.MensajeRepositorio;
import bo.aportaya.conversaciones.infraestructura.chat.MiembrosDelSocioPorReplica;
import bo.aportaya.conversaciones.infraestructura.chat.ParticipanteRepositorio;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Lo unico que hace avanzar una conversacion, siempre con su fila bloqueada (ADR-071, R-CHT-04): la secuencia (un
 * mensaje) y la version (todo evento). Cada avance escribe su {@code evento_conversacion} y su outbox en la misma
 * transaccion (regla 98.3.3).
 */
@Component
public class FeedDeLaConversacion {

    /** Tope del contrato para los destinatarios del aviso push (LOTES §Contratos). */
    static final int DESTINATARIOS_POR_AVISO = 20;

    private final ConversacionRepositorio conversaciones;
    private final MensajeRepositorio mensajes;
    private final AdjuntoRepositorio adjuntos;
    private final ParticipanteRepositorio participantes;
    private final MiembrosDelSocioPorReplica miembros;
    private final EventosDelChat eventos;
    private final int diasDeRetencion;

    public FeedDeLaConversacion(
            ConversacionRepositorio conversaciones,
            MensajeRepositorio mensajes,
            AdjuntoRepositorio adjuntos,
            ParticipanteRepositorio participantes,
            MiembrosDelSocioPorReplica miembros,
            EventosDelChat eventos,
            @Value("${aportaya.conversaciones.retencion-dias}") int diasDeRetencion) {
        if (diasDeRetencion < 1) {
            throw new IllegalStateException("aportaya.conversaciones.retencion-dias tiene que ser >= 1");
        }
        this.conversaciones = conversaciones;
        this.mensajes = mensajes;
        this.adjuntos = adjuntos;
        this.participantes = participantes;
        this.miembros = miembros;
        this.eventos = eventos;
        this.diasDeRetencion = diasDeRetencion;
    }

    /**
     * Guarda un mensaje nuevo con la conversacion YA bloqueada por quien llama: secuencia y version +1, el mensaje, el
     * adjunto atado (R-CHT-05), el evento MENSAJE_NUEVO y los dos eventos de outbox.
     */
    public MensajeDelChat mensajeNuevo(
            DSLContext dsl,
            Participacion p,
            UUID autor,
            UUID idCliente,
            ContenidoDeMensaje contenido,
            Map<String, Object> datos,
            OffsetDateTime ahora,
            UUID correlacion) {
        ConversacionDelChat c = p.conversacion();
        long secuencia = c.ultimaSecuencia() + 1;
        long version = c.ultimaVersion() + 1;
        UUID id = UUID.randomUUID();
        mensajes.insertar(
                dsl,
                id,
                c.id(),
                secuencia,
                autor,
                p.lado(),
                idCliente,
                contenido,
                ahora.plusDays(diasDeRetencion),
                ahora);
        if (contenido.conAdjunto() && !adjuntos.atar(dsl, contenido.adjuntoId(), c.id(), autor, id)) {
            throw ErroresDelChat.adjuntoNoDisponible();
        }
        conversaciones.avanzar(dsl, c.id(), secuencia, version, ahora);
        eventos.registrar(dsl, c.id(), version, "MENSAJE_NUEVO", id, datos, ahora);
        eventos.publicado(dsl, c.id(), version, "MENSAJE_NUEVO", id, c.clienteId(), c.socioId(), ahora, correlacion);
        Lado destino = p.lado().otro();
        eventos.mensajeRecibido(dsl, c.id(), id, destino, destinatarios(dsl, c, destino, ahora), ahora, correlacion);
        return mensajes.ver(dsl, c.id(), id).orElseThrow();
    }

    /** Cualquier otro cambio visible (reaccion, borrado, bloqueo, retiro): version +1 con su evento y su outbox. */
    public long cambio(
            DSLContext dsl,
            ConversacionDelChat bloqueada,
            String tipo,
            UUID mensaje,
            Map<String, Object> datos,
            OffsetDateTime ahora,
            UUID correlacion) {
        long version = bloqueada.ultimaVersion() + 1;
        conversaciones.avanzar(dsl, bloqueada.id(), bloqueada.ultimaSecuencia(), version, null);
        eventos.registrar(dsl, bloqueada.id(), version, tipo, mensaje, datos, ahora);
        eventos.publicado(
                dsl,
                bloqueada.id(),
                version,
                tipo,
                mensaje,
                bloqueada.clienteId(),
                bloqueada.socioId(),
                ahora,
                correlacion);
        return version;
    }

    /** Usuarios del lado destino que no silenciaron la conversacion ni la bloquearon (maximo 20). */
    private List<UUID> destinatarios(DSLContext dsl, ConversacionDelChat c, Lado destino, OffsetDateTime ahora) {
        if (c.bloqueadaPor(destino)) {
            return List.of();
        }
        List<UUID> candidatos = destino == Lado.CLIENTE
                ? List.of(c.clienteId())
                : miembros.atendedores(c.socioId(), DESTINATARIOS_POR_AVISO);
        return participantes.noSilenciados(dsl, c.id(), destino, candidatos, ahora);
    }
}
