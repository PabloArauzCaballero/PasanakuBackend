package bo.aportaya.tarifas.infraestructura;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * Los parametros financieros que rigen a un grupo, congelados al iniciar (R-TAR-17, CU-132).
 *
 * <p>Congelar es una sola sentencia: para cada parametro (y nivel) toma la version {@code APROBADA} ya vigente y la
 * copia al grupo, y solo si el grupo no tenia nada congelado (un parametro nuevo, aprobado despues, tampoco entra).
 * {@code uq_parametro_congelado_grupo} decide si ya estaba: una version aprobada despues NO cambia lo
 * que el grupo congelo. La tabla es append-only (D-modelo: UPDATE y DELETE revocados), asi que el grupo no se corrige.
 */
@Component
public class ParametroCongeladoRepositorio {

    /** Una fila congelada, con el codigo del parametro para poder leerla. */
    public record Congelado(
            String codigo, String nivel, BigDecimal valor, String moneda, UUID versionId, OffsetDateTime congeladoEn) {}

    /** Congela las versiones vigentes para el grupo. Devuelve cuantas filas escribio (0 si ya estaba congelado). */
    public int congelar(DSLContext dsl, UUID grupoId, OffsetDateTime ahora) {
        return dsl.execute(
                """
                INSERT INTO tarifas.parametro_congelado_grupo
                    (grupo_id, parametro_id, version_parametro_id, nivel_codigo, congelado_en)
                SELECT DISTINCT ON (v.parametro_id, COALESCE(v.nivel_codigo, ''))
                       ?::uuid, v.parametro_id, v.id, v.nivel_codigo, ?::timestamptz
                  FROM tarifas.version_parametro v
                 WHERE v.estado = 'APROBADA' AND v.vigente_desde <= ?::timestamptz
                   AND NOT EXISTS (SELECT 1 FROM tarifas.parametro_congelado_grupo g WHERE g.grupo_id = ?::uuid)
                 ORDER BY v.parametro_id, COALESCE(v.nivel_codigo, ''), v.vigente_desde DESC, v.id DESC
                ON CONFLICT (grupo_id, parametro_id, COALESCE(nivel_codigo, '')) DO NOTHING
                """,
                grupoId,
                ahora,
                ahora,
                grupoId);
    }

    /** Lo que el grupo congelo, ordenado por codigo y nivel (determinista). */
    public List<Congelado> deGrupo(DSLContext dsl, UUID grupoId) {
        return dsl.fetch(
                        """
                        SELECT p.codigo, c.nivel_codigo, v.valor, v.moneda, v.id AS version_id, c.congelado_en
                          FROM tarifas.parametro_congelado_grupo c
                          JOIN tarifas.parametro_financiero p ON p.id = c.parametro_id
                          JOIN tarifas.version_parametro v ON v.id = c.version_parametro_id
                         WHERE c.grupo_id = ?
                         ORDER BY p.codigo, COALESCE(c.nivel_codigo, ''), c.id
                        """,
                        grupoId)
                .map(r -> new Congelado(
                        r.get("codigo", String.class),
                        r.get("nivel_codigo", String.class),
                        r.get("valor", BigDecimal.class),
                        r.get("moneda", String.class),
                        r.get("version_id", UUID.class),
                        r.get("congelado_en", OffsetDateTime.class)));
    }
}
