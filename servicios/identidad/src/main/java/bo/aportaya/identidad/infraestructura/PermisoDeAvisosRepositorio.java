package bo.aportaya.identidad.infraestructura;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * {@code consentimiento} de tipo MARKETING, por canal. Cada «si» es una fila nueva; el «no» le pone fecha a la vigente y
 * la base la sella (R-AUD-16). Nada se borra: las filas son el historial.
 */
@Component
public class PermisoDeAvisosRepositorio {

    /** Pone en fila las decisiones de la misma persona: dos toques a la vez no dejan dos permisos vigentes. */
    public void bloquear(DSLContext dsl, UUID usuarioId, String canal) {
        dsl.execute(
                "SELECT pg_advisory_xact_lock(hashtextextended(?, 0))", "permiso-avisos:" + canal + ":" + usuarioId);
    }

    public Optional<Vigente> vigente(DSLContext dsl, UUID usuarioId, String canal) {
        return dsl.resultQuery(
                        """
                        SELECT id, version_documento, fecha_hora FROM identidad.consentimiento
                         WHERE usuario_id = ? AND tipo = 'MARKETING' AND canal = ? AND otorgado AND revocado_en IS NULL
                         ORDER BY fecha_hora DESC, id LIMIT 1
                        """,
                        usuarioId,
                        canal)
                .fetchOptional(f -> new Vigente(
                        f.get("id", UUID.class),
                        f.get("version_documento", String.class),
                        f.get("fecha_hora", OffsetDateTime.class)));
    }

    /** De esas personas, las que hoy lo permiten. Se usa como proceso del sistema: cruza la politica de fila. */
    public List<UUID> vigentes(DSLContext dsl, Collection<UUID> personas, String canal) {
        return dsl.resultQuery(
                        """
                        SELECT DISTINCT usuario_id FROM identidad.consentimiento
                         WHERE usuario_id = ANY (?::uuid[]) AND tipo = 'MARKETING' AND canal = ? AND otorgado
                           AND revocado_en IS NULL
                         ORDER BY usuario_id
                        """,
                        personas.toArray(UUID[]::new),
                        canal)
                .fetch(0, UUID.class);
    }

    /** La hora de la ultima decision de la persona, sea «si» o retiro. */
    public Optional<OffsetDateTime> ultimaDecision(DSLContext dsl, UUID usuarioId, String canal) {
        return dsl.resultQuery(
                        """
                        SELECT max(GREATEST(fecha_hora, revocado_en)) FROM identidad.consentimiento
                         WHERE usuario_id = ? AND tipo = 'MARKETING' AND canal = ?
                        """,
                        usuarioId,
                        canal)
                .fetchOptional(0, OffsetDateTime.class);
    }

    public void otorgar(DSLContext dsl, Constancia c) {
        dsl.execute(
                """
                INSERT INTO identidad.consentimiento
                    (id, usuario_id, tipo, canal, version_documento, hash_documento, otorgado, fecha_hora, ip_origen,
                     agente_usuario)
                VALUES (gen_random_uuid(), ?, 'MARKETING', ?, ?, ?, true, ?::timestamptz, ?::inet, ?)
                """,
                c.usuarioId(),
                c.canal(),
                c.version(),
                c.huella(),
                c.cuando(),
                c.ip(),
                c.agente());
    }

    /** Todas las vigentes de ese canal: retirar es retirar, aunque hubiera mas de una. */
    public void retirar(DSLContext dsl, UUID usuarioId, String canal, OffsetDateTime cuando) {
        dsl.execute(
                """
                UPDATE identidad.consentimiento SET revocado_en = ?::timestamptz
                 WHERE usuario_id = ? AND tipo = 'MARKETING' AND canal = ? AND revocado_en IS NULL
                """,
                cuando,
                usuarioId,
                canal);
    }

    public record Vigente(UUID id, String version, OffsetDateTime desde) {}

    public record Constancia(
            UUID usuarioId,
            String canal,
            String version,
            String huella,
            OffsetDateTime cuando,
            String ip,
            String agente) {}
}
