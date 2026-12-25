package bo.aportaya.cumplimiento.cribados.infraestructura;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Repository;

/** {@code cumplimiento.freno_de_salidas}: quien no puede sacar dinero por ahora, y por que control (R-UIF-22). */
@Repository
public class FrenosRepositorio {

    public enum Causa {
        CONTROL_DE_ALTA,
        COINCIDENCIA
    }

    /** Los cambios de una misma persona van de a uno: el aviso que sale tiene que decir como quedo. */
    public void bloquearPersona(DSLContext dsl, UUID usuarioId) {
        dsl.execute("SELECT pg_advisory_xact_lock(hashtextextended(?, 0))", "freno_de_salidas:" + usuarioId);
    }

    public boolean frenada(DSLContext dsl, UUID usuarioId) {
        return dsl.fetchOne(
                        """
                        SELECT EXISTS (SELECT 1 FROM cumplimiento.freno_de_salidas
                                        WHERE usuario_id = ? AND liberado_en IS NULL)
                        """,
                        usuarioId)
                .get(0, Boolean.class);
    }

    /** Cuando se puso o se libero por ultima vez un freno de esa persona. */
    public Optional<OffsetDateTime> ultimoCambio(DSLContext dsl, UUID usuarioId) {
        return Optional.ofNullable(dsl.fetchOne(
                        """
                        SELECT max(GREATEST(puesto_en, liberado_en)) FROM cumplimiento.freno_de_salidas WHERE usuario_id = ?
                        """,
                        usuarioId)
                .get(0, OffsetDateTime.class));
    }

    public boolean poner(DSLContext dsl, UUID usuarioId, Causa causa, UUID origenId, OffsetDateTime ahora) {
        return dsl.execute(
                        """
                        INSERT INTO cumplimiento.freno_de_salidas (usuario_id, causa, origen_id, puesto_en)
                        VALUES (?, ?, ?, ?::timestamptz) ON CONFLICT (origen_id) DO NOTHING
                        """,
                        usuarioId,
                        causa.name(),
                        origenId,
                        ahora)
                == 1;
    }

    /** {@code false} si no habia un freno vigente de ese origen. Quien puede, lo comprueba tambien la base. */
    public boolean liberar(DSLContext dsl, UUID origenId, Optional<UUID> por, OffsetDateTime ahora) {
        return dsl.execute(
                        """
                        UPDATE cumplimiento.freno_de_salidas SET liberado_por = ?::uuid, liberado_en = ?::timestamptz
                         WHERE origen_id = ? AND liberado_en IS NULL
                        """,
                        por.orElse(null),
                        ahora,
                        origenId)
                == 1;
    }

    public record Freno(UUID usuarioId, Optional<UUID> liberadoPor, boolean vigente) {}

    public Optional<Freno> de(DSLContext dsl, UUID origenId) {
        return dsl.fetchOptional(
                        """
                        SELECT usuario_id, liberado_por, liberado_en FROM cumplimiento.freno_de_salidas WHERE origen_id = ?
                        """,
                        origenId)
                .map(f -> new Freno(
                        f.get("usuario_id", UUID.class),
                        Optional.ofNullable(f.get("liberado_por", UUID.class)),
                        f.get("liberado_en", OffsetDateTime.class) == null));
    }

    /**
     * Si ya se la cribo por una identidad aprobada: el control de alta es solo la primera vez. No alcanza con que la haya
     * alcanzado el recorrido de una lista, que puede pasar antes de que llegue el aviso de su alta. Quien ya operaba cuando se
     * encendio el control no pasa por el (R-UIF-25).
     */
    public boolean yaPasoElAlta(DSLContext dsl, UUID usuarioId) {
        return dsl.fetchOne(
                        """
                        SELECT EXISTS (SELECT 1 FROM cumplimiento.persona_por_cribar
                                        WHERE usuario_id = ? AND (cribada_en IS NOT NULL OR ya_operaba))
                        """,
                        usuarioId)
                .get(0, Boolean.class);
    }
}
