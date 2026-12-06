package bo.aportaya.conversaciones.infraestructura.tiempo_real;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Component;

/**
 * Posiciones de entrega y lectura de {@code participante_conversacion} (R-CHT-04): nunca retroceden, porque el
 * {@code GREATEST} va en la escritura y no en un {@code if} previo (regla 96.3.2). Dos dispositivos que marcan a la vez
 * dejan la mayor.
 */
@Component
public class LecturaRepositorio {

    /** Bloquea la conversacion (las versiones del feed se numeran de a una) y devuelve su ultima secuencia. */
    public Optional<Long> bloquear(DSLContext dsl, UUID conversacionId) {
        Record fila = dsl.fetchOne(
                "SELECT ultima_secuencia FROM conversaciones.conversacion WHERE id = ? FOR UPDATE", conversacionId);
        return Optional.ofNullable(fila).map(f -> f.get(0, Long.class));
    }

    /**
     * Avanza las dos posiciones de la persona hasta {@code hasta} (la fila del participante del lado del socio la crea
     * el primer marcado de un miembro que todavia no tenia). Devuelve las posiciones de antes y de despues.
     */
    public Avance avanzar(DSLContext dsl, UUID conversacionId, UUID usuarioId, String lado, long hasta) {
        Record antes = dsl.fetchOne(
                """
                SELECT ultima_secuencia_entregada, ultima_secuencia_leida FROM conversaciones.participante_conversacion
                WHERE conversacion_id = ? AND usuario_id = ? FOR UPDATE
                """,
                conversacionId,
                usuarioId);
        long entregadaAntes = antes == null ? 0 : antes.get(0, Long.class);
        long leidaAntes = antes == null ? 0 : antes.get(1, Long.class);
        Record despues = dsl.fetchOne(
                """
                INSERT INTO conversaciones.participante_conversacion
                    (id, conversacion_id, usuario_id, lado, ultima_secuencia_entregada, ultima_secuencia_leida,
                     actualizado_en)
                VALUES (gen_random_uuid(), ?, ?, ?, ?, ?, now())
                ON CONFLICT (conversacion_id, usuario_id) DO UPDATE SET
                    ultima_secuencia_entregada = GREATEST(participante_conversacion.ultima_secuencia_entregada,
                                                          EXCLUDED.ultima_secuencia_entregada),
                    ultima_secuencia_leida = GREATEST(participante_conversacion.ultima_secuencia_leida,
                                                      EXCLUDED.ultima_secuencia_leida),
                    actualizado_en = now()
                RETURNING ultima_secuencia_entregada, ultima_secuencia_leida
                """,
                conversacionId,
                usuarioId,
                lado,
                hasta,
                hasta);
        return new Avance(entregadaAntes, leidaAntes, despues.get(0, Long.class), despues.get(1, Long.class));
    }

    /** Alguno de los participantes apago el visto, en esta conversacion o en general (C3). */
    public boolean vistoApagado(DSLContext dsl, UUID conversacionId) {
        Record fila = dsl.fetchOne(
                """
                SELECT EXISTS (
                    SELECT 1 FROM conversaciones.participante_conversacion p
                      LEFT JOIN conversaciones.preferencia_chat pr ON pr.usuario_id = p.usuario_id
                     WHERE p.conversacion_id = ?
                       AND (p.visto_desactivado OR coalesce(pr.visto_desactivado_global, false)))
                """,
                conversacionId);
        return Boolean.TRUE.equals(fila.get(0, Boolean.class));
    }

    /** Un evento nuevo del feed con la version siguiente de la conversacion (ya bloqueada). */
    public Publicado registrarEvento(DSLContext dsl, UUID conversacionId, String tipo, String datosJson) {
        Record c = dsl.fetchOne(
                """
                UPDATE conversaciones.conversacion SET ultima_version = ultima_version + 1 WHERE id = ?
                RETURNING ultima_version, cliente_id, socio_comercial_id, now()
                """,
                conversacionId);
        long version = c.get(0, Long.class);
        OffsetDateTime ahora = c.get(3, OffsetDateTime.class);
        dsl.execute(
                """
                INSERT INTO conversaciones.evento_conversacion (id, conversacion_id, version, tipo, datos, ocurrido_en)
                VALUES (gen_random_uuid(), ?, ?, ?, ?::jsonb, now())
                """,
                conversacionId,
                version,
                tipo,
                datosJson);
        return new Publicado(version, c.get(1, UUID.class), c.get(2, UUID.class), ahora);
    }

    public record Avance(long entregadaAntes, long leidaAntes, long entregada, long leida) {}

    public record Publicado(long version, UUID clienteId, UUID socioId, OffsetDateTime ocurridoEn) {}
}
