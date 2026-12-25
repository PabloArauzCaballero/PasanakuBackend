package bo.aportaya.cumplimiento.cribados.infraestructura;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Repository;

/** Quien espera su cribado ({@code persona_por_cribar}) y hasta donde llego cada lista ({@code recorrido_de_lista}). */
@Repository
public class PersonasPorCribarRepositorio {

    public record Pedida(UUID id, UUID usuarioId, UUID verificacionId) {}

    public record Recorrido(Optional<UUID> ultimo, boolean terminado) {}

    /** Vacio si esa verificacion ya estaba anotada. */
    public Optional<UUID> pedir(
            DSLContext dsl, UUID usuarioId, UUID verificacionId, boolean yaOperaba, OffsetDateTime ahora) {
        return dsl.fetchOptional(
                        """
                        INSERT INTO cumplimiento.persona_por_cribar (usuario_id, verificacion_id, ya_operaba, pedido_en)
                        VALUES (?, ?, ?, ?::timestamptz) ON CONFLICT (verificacion_id) DO NOTHING RETURNING id
                        """,
                        usuarioId,
                        verificacionId,
                        yaOperaba,
                        ahora)
                .map(f -> f.get("id", UUID.class));
    }

    /**
     * Una aprobacion de antes de encender el control: la persona ya operaba. No espera nada (la alcanza el recorrido, que
     * empieza solo contando), pero queda anotado para que su proxima verificacion no se tome por un alta (R-UIF-25).
     */
    public void yaOperaba(DSLContext dsl, UUID usuarioId, UUID verificacionId, OffsetDateTime ahora) {
        dsl.execute(
                """
                INSERT INTO cumplimiento.persona_por_cribar (usuario_id, verificacion_id, ya_operaba, pedido_en, cribada_en)
                VALUES (?, ?, true, ?::timestamptz, ?::timestamptz) ON CONFLICT (verificacion_id) DO NOTHING
                """,
                usuarioId,
                verificacionId,
                ahora,
                ahora);
    }

    /** Las que esperan, de la mas vieja a la mas nueva, despues de {@code tras}. */
    public List<Pedida> pendientes(DSLContext dsl, Optional<UUID> tras, int limite) {
        return dsl.fetch(
                        """
                        SELECT id, usuario_id, verificacion_id FROM cumplimiento.persona_por_cribar
                         WHERE cribada_en IS NULL
                           AND (?::uuid IS NULL OR (pedido_en, id) > (
                                 SELECT p.pedido_en, p.id FROM cumplimiento.persona_por_cribar p WHERE p.id = ?::uuid))
                         ORDER BY pedido_en, id LIMIT ?
                        """,
                        tras.orElse(null),
                        tras.orElse(null),
                        limite)
                .map(f -> new Pedida(
                        f.get("id", UUID.class),
                        f.get("usuario_id", UUID.class),
                        f.get("verificacion_id", UUID.class)));
    }

    public void hecha(DSLContext dsl, UUID id, OffsetDateTime ahora) {
        dsl.execute(
                "UPDATE cumplimiento.persona_por_cribar SET cribada_en = ?::timestamptz WHERE id = ? AND cribada_en IS NULL",
                ahora,
                id);
    }

    /** De esas personas, las que ya tienen un cribado con esas versiones. */
    public Set<UUID> yaCribadas(DSLContext dsl, Collection<UUID> usuarioIds, String versiones) {
        return new HashSet<>(dsl.fetch(
                        """
                        SELECT DISTINCT usuario_id FROM cumplimiento.cribado_contraparte
                         WHERE tipo_contraparte = 'PERSONA_NATURAL' AND versiones_listas = ?
                           AND usuario_id = ANY(?::uuid[])
                        """,
                        versiones,
                        usuarioIds.toArray(UUID[]::new))
                .getValues(0, UUID.class));
    }

    /** El recorrido de esas versiones; lo empieza si todavia no existe. */
    public Recorrido recorrido(DSLContext dsl, String versiones, OffsetDateTime ahora) {
        dsl.execute(
                """
                INSERT INTO cumplimiento.recorrido_de_lista (versiones_listas, personas, empezado_en)
                VALUES (?, 0, ?::timestamptz) ON CONFLICT (versiones_listas) DO NOTHING
                """,
                versiones,
                ahora);
        var f = dsl.fetchOne(
                "SELECT ultimo_usuario_id, terminado_en FROM cumplimiento.recorrido_de_lista WHERE versiones_listas = ?",
                versiones);
        return new Recorrido(
                Optional.ofNullable(f.get("ultimo_usuario_id", UUID.class)),
                f.get("terminado_en", OffsetDateTime.class) != null);
    }

    /** La precondicion va en la escritura: {@code false} si otra replica ya paso de {@code desde}. */
    public boolean avanzar(
            DSLContext dsl,
            String versiones,
            Optional<UUID> desde,
            Optional<UUID> hasta,
            int personas,
            OffsetDateTime fin) {
        return dsl.execute(
                        """
                        UPDATE cumplimiento.recorrido_de_lista
                           SET ultimo_usuario_id = COALESCE(?::uuid, ultimo_usuario_id), personas = personas + ?,
                               terminado_en = ?::timestamptz
                         WHERE versiones_listas = ? AND terminado_en IS NULL
                           AND ultimo_usuario_id IS NOT DISTINCT FROM ?::uuid
                        """,
                        hasta.orElse(null),
                        personas,
                        fin,
                        versiones,
                        desde.orElse(null))
                == 1;
    }
}
