package bo.aportaya.conversaciones.infraestructura.chat;

import static bo.aportaya.conversaciones.generado.Tables.ADJUNTO_CHAT;
import static bo.aportaya.conversaciones.generado.Tables.MENSAJE_CHAT;

import bo.aportaya.conversaciones.dominio.chat.AdjuntoDelChat;
import bo.aportaya.conversaciones.generado.tables.records.AdjuntoChatRecord;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import org.jooq.DSLContext;
import org.springframework.stereotype.Repository;

/**
 * Los adjuntos del chat (CU-152, ADR-034). Nacen PENDIENTE; un mensaje los ata una sola vez (R-CHT-05, que la base
 * vuelve a exigir); la retencion los da de baja. La clave del objeto no sale de este servicio.
 */
@Repository
public class AdjuntoRepositorio {

    public void insertar(
            DSLContext dsl,
            UUID id,
            UUID conversacion,
            UUID subidoPor,
            String clave,
            String tipo,
            long bytes,
            String hash,
            Integer duracionMs,
            OffsetDateTime ahora) {
        dsl.insertInto(ADJUNTO_CHAT)
                .set(ADJUNTO_CHAT.ID, id)
                .set(ADJUNTO_CHAT.CONVERSACION_ID, conversacion)
                .set(ADJUNTO_CHAT.SUBIDO_POR, subidoPor)
                .set(ADJUNTO_CHAT.CLAVE_OBJETO, clave)
                .set(ADJUNTO_CHAT.TIPO_DETECTADO, tipo)
                .set(ADJUNTO_CHAT.BYTES, bytes)
                .set(ADJUNTO_CHAT.HASH_ARCHIVO, hash)
                .set(ADJUNTO_CHAT.DURACION_MS, duracionMs)
                .set(ADJUNTO_CHAT.ESTADO, "PENDIENTE")
                .set(ADJUNTO_CHAT.CREADO_EN, ahora)
                .execute();
    }

    public Optional<AdjuntoDelChat> ver(DSLContext dsl, UUID conversacion, UUID id) {
        return dsl.selectFrom(ADJUNTO_CHAT)
                .where(ADJUNTO_CHAT.ID.eq(id).and(ADJUNTO_CHAT.CONVERSACION_ID.eq(conversacion)))
                .fetchOptional()
                .map(AdjuntoRepositorio::aDominio);
    }

    /** Ata un adjunto PENDIENTE de esa conversacion y de esa persona. {@code false}: no estaba disponible. */
    public boolean atar(DSLContext dsl, UUID id, UUID conversacion, UUID autor, UUID mensaje) {
        return dsl.update(ADJUNTO_CHAT)
                        .set(ADJUNTO_CHAT.MENSAJE_CHAT_ID, mensaje)
                        .set(ADJUNTO_CHAT.ESTADO, "ADJUNTO")
                        .where(ADJUNTO_CHAT.ID.eq(id))
                        .and(ADJUNTO_CHAT.CONVERSACION_ID.eq(conversacion))
                        .and(ADJUNTO_CHAT.SUBIDO_POR.eq(autor))
                        .and(ADJUNTO_CHAT.ESTADO.eq("PENDIENTE"))
                        .and(ADJUNTO_CHAT.MENSAJE_CHAT_ID.isNull())
                        .execute()
                == 1;
    }

    public Map<UUID, AdjuntoDelChat> deMensajes(DSLContext dsl, Collection<UUID> mensajes) {
        if (mensajes.isEmpty()) {
            return Map.of();
        }
        return dsl.selectFrom(ADJUNTO_CHAT).where(ADJUNTO_CHAT.MENSAJE_CHAT_ID.in(mensajes)).fetch().stream()
                .map(AdjuntoRepositorio::aDominio)
                .collect(Collectors.toMap(AdjuntoDelChat::mensajeId, a -> a));
    }

    /** Adjuntos subidos por la persona desde un instante (limite de envio de adjuntos, C8). */
    public List<OffsetDateTime> subidosDesde(DSLContext dsl, UUID autor, OffsetDateTime desde) {
        return dsl.select(ADJUNTO_CHAT.CREADO_EN)
                .from(ADJUNTO_CHAT)
                .where(ADJUNTO_CHAT.SUBIDO_POR.eq(autor).and(ADJUNTO_CHAT.CREADO_EN.gt(desde)))
                .orderBy(ADJUNTO_CHAT.CREADO_EN.asc())
                .fetch(ADJUNTO_CHAT.CREADO_EN);
    }

    /** Retencion: los PENDIENTE abandonados y los de mensajes ya purgados, que siguen vivos. */
    public List<AdjuntoDelChat> paraDarDeBaja(DSLContext dsl, OffsetDateTime pendientesAntesDe, int lote) {
        var deMensajePurgado = ADJUNTO_CHAT.MENSAJE_CHAT_ID.in(
                dsl.select(MENSAJE_CHAT.ID).from(MENSAJE_CHAT).where(MENSAJE_CHAT.CONTENIDO_PURGADO_EN.isNotNull()));
        return dsl.selectFrom(ADJUNTO_CHAT)
                .where(ADJUNTO_CHAT.ESTADO.eq("PENDIENTE").and(ADJUNTO_CHAT.CREADO_EN.lt(pendientesAntesDe)))
                .or(ADJUNTO_CHAT.ESTADO.eq("ADJUNTO").and(deMensajePurgado))
                .orderBy(ADJUNTO_CHAT.CREADO_EN.asc(), ADJUNTO_CHAT.ID.asc())
                .limit(lote)
                .fetch()
                .map(AdjuntoRepositorio::aDominio);
    }

    public boolean darDeBaja(DSLContext dsl, UUID id) {
        return dsl.update(ADJUNTO_CHAT)
                        .set(ADJUNTO_CHAT.ESTADO, "DE_BAJA")
                        .where(ADJUNTO_CHAT.ID.eq(id).and(ADJUNTO_CHAT.ESTADO.ne("DE_BAJA")))
                        .execute()
                == 1;
    }

    static AdjuntoDelChat aDominio(AdjuntoChatRecord r) {
        return new AdjuntoDelChat(
                r.getId(),
                r.getConversacionId(),
                r.getMensajeChatId(),
                r.getSubidoPor(),
                r.getClaveObjeto(),
                r.getTipoDetectado(),
                r.getBytes(),
                r.getDuracionMs(),
                r.getAncho(),
                r.getAlto(),
                r.getEstado());
    }
}
