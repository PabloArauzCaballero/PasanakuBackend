package bo.aportaya.identidad.infraestructura;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/** CU-197 · Lecturas de la invitacion del operador: la ultima, su politica y si la persona ya definio su clave. */
@Component
public class InvitacionesDeOperadorRepositorio {

    private static final String PROPOSITO = "INVITACION_OPERADOR";

    public record Ultima(
            String estado,
            String destinoEnmascarado,
            OffsetDateTime emitidaEn,
            OffsetDateTime enviadaEn,
            OffsetDateTime venceEn) {}

    public record Operador(UUID usuarioId, String estado, boolean conClave) {}

    /** El id de la ruta puede ser el del usuario o el de su fila de personal interno, como en la ficha. */
    public Optional<Operador> operador(DSLContext dsl, UUID id) {
        return dsl.fetchOptional(
                        """
                        SELECT u.id, u.estado,
                               EXISTS (SELECT 1 FROM identidad.credencial_acceso c WHERE c.usuario_id = u.id) AS con_clave
                          FROM identidad.usuario u JOIN identidad.usuario_interno i ON i.usuario_id = u.id
                         WHERE u.id = ? OR i.id = ?
                        """,
                        id,
                        id)
                .map(f -> new Operador(
                        f.get("id", UUID.class),
                        f.get("estado", String.class),
                        Boolean.TRUE.equals(f.get("con_clave", Boolean.class))));
    }

    public Optional<Ultima> ultima(DSLContext dsl, UUID usuarioId) {
        return dsl.fetchOptional(
                        """
                        SELECT estado, destino_enmascarado, emitido_en, enviado_en, expira_en
                          FROM identidad.token_verificacion WHERE usuario_id = ? AND proposito = ?
                         ORDER BY emitido_en DESC, id LIMIT 1
                        """,
                        usuarioId,
                        PROPOSITO)
                .map(f -> new Ultima(
                        f.get("estado", String.class),
                        f.get("destino_enmascarado", String.class),
                        f.get("emitido_en", OffsetDateTime.class),
                        f.get("enviado_en", OffsetDateTime.class),
                        f.get("expira_en", OffsetDateTime.class)));
    }

    /**
     * Desde cuando se puede mandar otra, segun la espera y el tope diario de la politica vigente. Vacio: ya se puede.
     */
    public Optional<OffsetDateTime> esperaHasta(DSLContext dsl, UUID usuarioId, OffsetDateTime ahora) {
        return dsl.fetchOptional(
                        """
                        WITH p AS (SELECT cooldown_reenvio_segundos AS espera, max_emisiones_por_dia AS tope
                                     FROM identidad.politica_token
                                    WHERE proposito = ? AND vigente_desde <= ?::timestamptz
                                    ORDER BY vigente_desde DESC LIMIT 1),
                             e AS (SELECT emitido_en, row_number() OVER (ORDER BY emitido_en DESC) AS n
                                     FROM identidad.token_verificacion
                                    WHERE usuario_id = ? AND proposito = ?
                                      AND emitido_en > ?::timestamptz - interval '1 day')
                        SELECT greatest(
                                 (SELECT max(e.emitido_en) FROM e) + (SELECT espera FROM p) * interval '1 second',
                                 (SELECT e.emitido_en FROM e, p WHERE e.n = p.tope) + interval '1 day') AS hasta
                        """,
                        PROPOSITO,
                        ahora,
                        usuarioId,
                        PROPOSITO,
                        ahora)
                .map(f -> f.get("hasta", OffsetDateTime.class))
                .filter(hasta -> hasta.isAfter(ahora));
    }

    /** Un reenvio a la vez por persona: la espera se mira y se escribe bajo el mismo candado. */
    public void serializar(DSLContext dsl, UUID usuarioId) {
        dsl.execute("SELECT pg_advisory_xact_lock(hashtextextended(?, 0))", "invitacion:" + usuarioId);
    }
}
