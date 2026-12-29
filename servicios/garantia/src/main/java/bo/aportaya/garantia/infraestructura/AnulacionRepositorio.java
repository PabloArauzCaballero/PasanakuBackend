package bo.aportaya.garantia.infraestructura;

import bo.aportaya.plataforma.dominio.Dinero;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;

/**
 * Las propuestas de anulacion y sus decisiones, las dos append-only (R-GAR-32). Las reglas se repiten en la base: la
 * escritura toma el mismo candado del expediente que {@link ExpedienteRepositorio#bloquear}.
 */
public final class AnulacionRepositorio {

    public record Propuesta(
            UUID id,
            UUID expedienteId,
            String motivo,
            UUID propuestaPor,
            OffsetDateTime propuestaEn,
            String decision,
            UUID decididaPor) {

        public boolean pendiente() {
            return decision == null;
        }
    }

    public record Pendiente(
            UUID expedienteId,
            UUID usuarioId,
            String codigoExpediente,
            String tipo,
            String severidad,
            Dinero montoInvolucrado,
            String motivo,
            UUID propuestaPor,
            OffsetDateTime propuestaEn) {}

    private static final String CON_DECISION =
            """
            SELECT p.id, p.registro_id, p.motivo, p.propuesta_por, p.propuesta_en, d.decision, d.decidida_por
              FROM garantia.propuesta_de_anulacion p
              LEFT JOIN garantia.decision_de_anulacion d ON d.propuesta_de_anulacion_id = p.id
             WHERE p.registro_id = ?
            """;

    /** Sin terminados ni el propio: lo que una segunda persona puede decidir. */
    private static final String PAGINA =
            """
            SELECT r.id AS expediente_id, r.usuario_id, r.codigo_expediente, r.tipo, r.severidad, r.monto_involucrado,
                   r.moneda, p.motivo, p.propuesta_por, p.propuesta_en
              FROM garantia.propuesta_de_anulacion p
              JOIN garantia.registro_incumplimiento r ON r.id = p.registro_id
             WHERE r.usuario_id <> ?
               AND NOT EXISTS (SELECT 1 FROM garantia.decision_de_anulacion d WHERE d.propuesta_de_anulacion_id = p.id)
               AND NOT EXISTS (SELECT 1 FROM garantia.historial_estado_incumplimiento h
                                WHERE h.registro_id = r.id AND h.estado_nuevo
                                      IN ('SUBSANADO', 'CASTIGADO_INCOBRABLE', 'ANULADO_POR_ERROR', 'PRESCRITO'))
             ORDER BY p.propuesta_en, p.id LIMIT ? OFFSET ?
            """;

    /** El mismo filtro que {@link #PAGINA}. */
    private static final String TOTAL =
            """
            SELECT count(*)
              FROM garantia.propuesta_de_anulacion p
              JOIN garantia.registro_incumplimiento r ON r.id = p.registro_id
             WHERE r.usuario_id <> ?
               AND NOT EXISTS (SELECT 1 FROM garantia.decision_de_anulacion d WHERE d.propuesta_de_anulacion_id = p.id)
               AND NOT EXISTS (SELECT 1 FROM garantia.historial_estado_incumplimiento h
                                WHERE h.registro_id = r.id AND h.estado_nuevo
                                      IN ('SUBSANADO', 'CASTIGADO_INCOBRABLE', 'ANULADO_POR_ERROR', 'PRESCRITO'))
            """;

    public Optional<Propuesta> pendienteDe(DSLContext dsl, UUID expedienteId) {
        return dsl.fetchOptional(CON_DECISION + " AND d.id IS NULL", expedienteId)
                .map(AnulacionRepositorio::propuesta);
    }

    public Optional<Propuesta> una(DSLContext dsl, UUID expedienteId, UUID propuestaId) {
        return dsl.fetchOptional(CON_DECISION + " AND p.id = ?", expedienteId, propuestaId)
                .map(AnulacionRepositorio::propuesta);
    }

    public void proponer(DSLContext dsl, UUID expedienteId, String motivo, UUID quien, OffsetDateTime ahora) {
        dsl.execute(
                """
                INSERT INTO garantia.propuesta_de_anulacion (id, registro_id, numero, motivo, propuesta_por, propuesta_en)
                SELECT ?, ?, count(*) + 1, ?, ?, ?::timestamptz FROM garantia.propuesta_de_anulacion WHERE registro_id = ?
                """,
                UUID.randomUUID(),
                expedienteId,
                motivo,
                quien,
                ahora,
                expedienteId);
    }

    public void decidir(DSLContext dsl, Propuesta p, boolean confirmada, UUID quien, OffsetDateTime ahora) {
        dsl.execute(
                """
                INSERT INTO garantia.decision_de_anulacion
                       (id, propuesta_de_anulacion_id, decision, propuesta_por, decidida_por, decidida_en)
                VALUES (?, ?, ?, ?, ?, ?::timestamptz)
                """,
                UUID.randomUUID(),
                p.id(),
                confirmada ? "CONFIRMADA" : "RECHAZADA",
                p.propuestaPor(),
                quien,
                ahora);
    }

    /** Hubo cobertura o deuda: anular dejaria dinero movido por un expediente que «no existio». */
    public boolean seMovioDinero(DSLContext dsl, UUID expedienteId) {
        return !dsl.fetch(
                        """
                        SELECT 1 FROM garantia.cobertura_incumplimiento WHERE registro_id = ? AND estado <> 'RECHAZADA'
                        UNION ALL SELECT 1 FROM garantia.deuda_participante WHERE registro_id = ?
                        """,
                        expedienteId,
                        expedienteId)
                .isEmpty();
    }

    /** La sancion que abrio una apelacion deja de valer. */
    public void revocarSanciones(DSLContext dsl, UUID expedienteId) {
        dsl.execute(
                "UPDATE garantia.sancion SET estado = 'REVOCADA', firme_en = NULL WHERE registro_id = ?", expedienteId);
    }

    public List<Pendiente> pendientes(DSLContext dsl, UUID quienPregunta, int limite, int desplazamiento) {
        return dsl.fetch(PAGINA, quienPregunta, limite, desplazamiento)
                .map(f -> new Pendiente(
                        f.get("expediente_id", UUID.class),
                        f.get("usuario_id", UUID.class),
                        f.get("codigo_expediente", String.class),
                        f.get("tipo", String.class),
                        f.get("severidad", String.class),
                        ImporteInvolucrado.de(f),
                        f.get("motivo", String.class),
                        f.get("propuesta_por", UUID.class),
                        f.get("propuesta_en", OffsetDateTime.class)));
    }

    public long contarPendientes(DSLContext dsl, UUID quienPregunta) {
        return dsl.fetchSingle(TOTAL, quienPregunta).get(0, Long.class);
    }

    private static Propuesta propuesta(Record f) {
        return new Propuesta(
                f.get("id", UUID.class),
                f.get("registro_id", UUID.class),
                f.get("motivo", String.class),
                f.get("propuesta_por", UUID.class),
                f.get("propuesta_en", OffsetDateTime.class),
                f.get("decision", String.class),
                f.get("decidida_por", UUID.class));
    }
}
