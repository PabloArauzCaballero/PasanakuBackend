package bo.aportaya.garantia.infraestructura;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Repository;

/** Las partidas a aclarar que siguen abiertas y sus firmas. Solo agrega filas. */
@Repository
public class PasosDePartidaRepositorio {

    private static final String ABIERTAS =
            """
            SELECT m.id, m.fondo_id, m.referencia_id, m.monto, f.moneda, f.grupo_id, a.origen, a.participante_id,
                   p.actor_id AS propuesta_por, m.fecha
              FROM garantia.movimiento_fondo m
              JOIN garantia.fondo_garantia f ON f.id = m.fondo_id
              JOIN garantia.paso_de_partida a ON a.movimiento_fondo_id = m.id AND a.paso = 'ANOTADA'
              LEFT JOIN garantia.paso_de_partida p ON p.movimiento_fondo_id = m.id AND p.paso = 'PROPUESTA'
             WHERE m.referencia_tipo IN ('PARTIDA_EN_FONDO', 'PARTIDA_EN_POZO')
               AND NOT EXISTS (SELECT 1 FROM garantia.movimiento_fondo x
                                WHERE x.fondo_id = m.fondo_id
                                  AND x.clave_idempotencia IN ('ANULA_ACLARAR|' || m.referencia_id,
                                                               'RESOLVER|' || m.referencia_id))
            """;

    public record Partida(
            UUID id,
            UUID fondoId,
            UUID referenciaId,
            BigDecimal monto,
            String moneda,
            UUID grupoId,
            String origen,
            UUID participanteId,
            UUID propuestaPor,
            OffsetDateTime anotadaEn) {}

    public List<Partida> abiertas(DSLContext dsl) {
        return dsl.fetch(ABIERTAS + " ORDER BY m.fecha, m.id LIMIT 200").map(PasosDePartidaRepositorio::partida);
    }

    public Optional<Partida> abierta(DSLContext dsl, UUID partidaId) {
        return dsl.fetchOptional(ABIERTAS + " AND m.id = ?", partidaId).map(PasosDePartidaRepositorio::partida);
    }

    /** Quien dio ese paso, si ya se dio. */
    public Optional<UUID> actor(DSLContext dsl, UUID partidaId, String paso) {
        return dsl.fetchOptional(
                        "SELECT actor_id FROM garantia.paso_de_partida WHERE movimiento_fondo_id = ? AND paso = ?",
                        partidaId,
                        paso)
                .map(r -> r.get(0, UUID.class));
    }

    public void firmar(DSLContext dsl, UUID partidaId, String paso, UUID actorId, String motivo, OffsetDateTime ahora) {
        dsl.execute(
                """
                INSERT INTO garantia.paso_de_partida (movimiento_fondo_id, paso, actor_id, motivo, registrado_en)
                VALUES (?, ?, ?, ?, ?::timestamptz)
                """,
                partidaId,
                paso,
                actorId,
                motivo,
                ahora);
    }

    /** El fondo de la partida, exista o no todavia abierta: sirve para tomar su candado. */
    public Optional<UUID> fondoDe(DSLContext dsl, UUID partidaId) {
        return dsl.fetchOptional("SELECT fondo_id FROM garantia.movimiento_fondo WHERE id = ?", partidaId)
                .map(r -> r.get(0, UUID.class));
    }

    private static Partida partida(Record r) {
        return new Partida(
                r.get("id", UUID.class),
                r.get("fondo_id", UUID.class),
                r.get("referencia_id", UUID.class),
                r.get("monto", BigDecimal.class),
                r.get("moneda", String.class),
                r.get("grupo_id", UUID.class),
                r.get("origen", String.class),
                r.get("participante_id", UUID.class),
                r.get("propuesta_por", UUID.class),
                r.get("fecha", OffsetDateTime.class));
    }
}
