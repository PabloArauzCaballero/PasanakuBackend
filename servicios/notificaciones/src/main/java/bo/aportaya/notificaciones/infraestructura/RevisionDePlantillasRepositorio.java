package bo.aportaya.notificaciones.infraestructura;

import bo.aportaya.notificaciones.dominio.RevisionDePlantilla.Detalle;
import bo.aportaya.notificaciones.dominio.RevisionDePlantilla.Propuesta;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Component;

/**
 * L11 · {@code plantilla_mensaje} and {@code version_plantilla} under four-eyes review: a proposal is a PENDIENTE
 * version that another operator approves or rejects.
 *
 * <p>Every state change carries its precondition in the UPDATE itself (rule 96.3.2): approving requires the row to be
 * PENDIENTE and proposed by someone else, so two simultaneous reviews leave exactly one winner and a self-approval
 * changes nothing. A version seeded before the flow has {@code estado_revision} NULL and rules as approved.
 */
@Component
public class RevisionDePlantillasRepositorio {

    public Optional<UUID> eventoPorTipo(DSLContext dsl, String tipo) {
        return Optional.ofNullable(
                        dsl.fetchOne("SELECT id FROM notificaciones.evento_notificable WHERE tipo = ?", tipo))
                .map(f -> f.get("id", UUID.class));
    }

    /** The plantilla, locked until the end of the transaction so two proposals cannot take the same number. */
    public Optional<String> canalBloqueando(DSLContext dsl, UUID plantillaId) {
        return Optional.ofNullable(dsl.fetchOne(
                        "SELECT canal FROM notificaciones.plantilla_mensaje WHERE id = ? FOR UPDATE", plantillaId))
                .map(f -> f.get("canal", String.class));
    }

    /** Empty when the code already exists (the UNIQUE index decides, not a previous SELECT: rule 91.2.4). */
    public Optional<UUID> insertarPlantilla(
            DSLContext dsl,
            String codigo,
            UUID eventoId,
            String canal,
            String descripcion,
            String categoria,
            String estadoAprobacion) {
        return Optional.ofNullable(dsl.fetchOne(
                        """
                        INSERT INTO notificaciones.plantilla_mensaje
                               (codigo, evento_id, canal, descripcion, categoria_proveedor, estado_aprobacion, activa)
                        VALUES (?, ?, ?, ?, ?, ?, FALSE)
                        ON CONFLICT (codigo) DO NOTHING
                        RETURNING id
                        """,
                        codigo,
                        eventoId,
                        canal,
                        descripcion,
                        categoria,
                        estadoAprobacion))
                .map(f -> f.get("id", UUID.class));
    }

    /** The proposal already created with this request key, if any. */
    public Optional<Propuesta> porClave(DSLContext dsl, UUID clave) {
        return Optional.ofNullable(dsl.fetchOne(
                        """
                        SELECT plantilla_id, id, version, estado_revision FROM notificaciones.version_plantilla
                         WHERE clave_idempotencia = ?::uuid
                        """,
                        clave))
                .map(RevisionDePlantillasRepositorio::propuesta);
    }

    /**
     * The next version for that plantilla and language, PENDIENTE. Empty when the key was already used: the caller then
     * reads it back with {@link #porClave}. The caller holds the plantilla lock ({@link #canalBloqueando}).
     */
    public Optional<Propuesta> insertarVersion(
            DSLContext dsl,
            UUID plantillaId,
            String idioma,
            String asunto,
            String cuerpo,
            String variablesJson,
            UUID propuestaPor,
            UUID clave,
            OffsetDateTime ahora) {
        return Optional.ofNullable(dsl.fetchOne(
                        """
                        INSERT INTO notificaciones.version_plantilla
                               (plantilla_id, version, idioma, asunto, cuerpo, variables, vigente_desde,
                                estado_revision, propuesta_por, clave_idempotencia)
                        SELECT ?::uuid, COALESCE(MAX(version), 0) + 1, ?, ?, ?, ?::jsonb, ?::timestamptz, 'PENDIENTE',
                               ?::uuid, ?::uuid
                          FROM notificaciones.version_plantilla
                         WHERE plantilla_id = ?::uuid AND idioma = ?
                        ON CONFLICT (clave_idempotencia) DO NOTHING
                        RETURNING plantilla_id, id, version, estado_revision
                        """,
                        plantillaId,
                        idioma,
                        asunto,
                        cuerpo,
                        variablesJson,
                        ahora,
                        propuestaPor,
                        clave,
                        plantillaId,
                        idioma))
                .map(RevisionDePlantillasRepositorio::propuesta);
    }

    public Optional<Detalle> detalle(DSLContext dsl, UUID versionId) {
        Record f = dsl.fetchOne(
                """
                SELECT v.plantilla_id, p.codigo, p.canal, v.id, v.version, v.idioma, v.asunto, v.cuerpo,
                       v.variables::text AS variables, COALESCE(v.estado_revision, 'APROBADA') AS estado_revision,
                       v.propuesta_por, v.revisada_en, v.motivo_rechazo
                  FROM notificaciones.version_plantilla v
                  JOIN notificaciones.plantilla_mensaje p ON p.id = v.plantilla_id
                 WHERE v.id = ?
                """,
                versionId);
        return Optional.ofNullable(f)
                .map(r -> new Detalle(
                        r.get("plantilla_id", UUID.class),
                        r.get("codigo", String.class),
                        r.get("canal", String.class),
                        r.get("id", UUID.class),
                        r.get("version", Integer.class),
                        r.get("idioma", String.class),
                        r.get("asunto", String.class),
                        r.get("cuerpo", String.class),
                        r.get("variables", String.class),
                        r.get("estado_revision", String.class),
                        r.get("propuesta_por", UUID.class),
                        r.get("revisada_en", OffsetDateTime.class),
                        r.get("motivo_rechazo", String.class)));
    }

    /** 1 if it was PENDIENTE and proposed by someone else; 0 otherwise (nothing changes). */
    public int aprobar(DSLContext dsl, UUID versionId, UUID revisor, OffsetDateTime ahora) {
        return dsl.execute(
                """
                UPDATE notificaciones.version_plantilla
                   SET estado_revision = 'APROBADA', revisada_por = ?::uuid, revisada_en = ?::timestamptz,
                       vigente_desde = ?::timestamptz
                 WHERE id = ?::uuid AND estado_revision = 'PENDIENTE' AND propuesta_por IS DISTINCT FROM ?::uuid
                """,
                revisor,
                ahora,
                ahora,
                versionId,
                revisor);
    }

    public int rechazar(DSLContext dsl, UUID versionId, UUID revisor, String motivo, OffsetDateTime ahora) {
        return dsl.execute(
                """
                UPDATE notificaciones.version_plantilla
                   SET estado_revision = 'RECHAZADA', revisada_por = ?::uuid, revisada_en = ?::timestamptz,
                       motivo_rechazo = ?
                 WHERE id = ?::uuid AND estado_revision = 'PENDIENTE' AND propuesta_por IS DISTINCT FROM ?::uuid
                """,
                revisor,
                ahora,
                motivo,
                versionId,
                revisor);
    }

    /** The previous ruling version of the same language stops ruling when the approved one starts. */
    public void cerrarAnteriores(DSLContext dsl, UUID plantillaId, String idioma, UUID aprobada, OffsetDateTime ahora) {
        dsl.execute(
                """
                UPDATE notificaciones.version_plantilla SET vigente_hasta = ?::timestamptz
                 WHERE plantilla_id = ?::uuid AND idioma = ? AND id <> ?::uuid AND vigente_hasta IS NULL
                   AND (estado_revision IS NULL OR estado_revision = 'APROBADA')
                """,
                ahora,
                plantillaId,
                idioma,
                aprobada);
    }

    /**
     * A NEW plantilla becomes active with its first approved version. One that already had a ruling version keeps
     * whatever {@code activa} it has: someone may have switched it off on purpose, and an edit does not undo that.
     */
    public void activarSiEsLaPrimera(DSLContext dsl, UUID plantillaId, UUID aprobada) {
        dsl.execute(
                """
                UPDATE notificaciones.plantilla_mensaje SET activa = TRUE
                 WHERE id = ? AND activa = FALSE
                   AND NOT EXISTS (SELECT 1 FROM notificaciones.version_plantilla
                                    WHERE plantilla_id = ? AND id <> ?
                                      AND (estado_revision IS NULL OR estado_revision = 'APROBADA'))
                """,
                plantillaId,
                plantillaId,
                aprobada);
    }

    private static Propuesta propuesta(Record f) {
        return new Propuesta(
                f.get("plantilla_id", UUID.class),
                f.get("id", UUID.class),
                f.get("version", Integer.class),
                f.get("estado_revision", String.class));
    }
}
