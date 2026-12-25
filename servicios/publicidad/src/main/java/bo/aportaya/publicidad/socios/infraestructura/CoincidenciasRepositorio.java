package bo.aportaya.publicidad.socios.infraestructura;

import bo.aportaya.publicidad.socios.dominio.CoincidenciaDeSocio;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/** Las coincidencias en listas sin resolver y quien intervino en cada expediente (E7, CU-143). */
@Component
public class CoincidenciasRepositorio {

    private static final String INTERVINO =
            """
            (e.abierto_por = ?::uuid
             OR EXISTS (SELECT 1 FROM publicidad.actuacion_expediente_kyb a
                         WHERE a.socio_comercial_id = e.socio_comercial_id AND a.realizada_por = ?::uuid
                           AND a.tipo <> 'DECISION'))
            """;

    private static final String PENDIENTES =
            """
            SELECT x.cribado_id, x.sobre, x.nombre, x.documento, x.listas_simuladas, s.id AS socio_id, s.razon_social,
                   e.motivo_decision IS NOT NULL AS espera_datos, e.creado_en AS desde,
            """
                    + INTERVINO
                    + """
                    AS intervine
              FROM publicidad.expediente_kyb_socio e
              JOIN publicidad.socio_comercial s ON s.id = e.socio_comercial_id
              JOIN LATERAL (
                    SELECT e.cribado_id, 'NEGOCIO' AS sobre, s.razon_social AS nombre, s.numero_documento AS documento,
                           e.listas_simuladas
                     WHERE e.resultado_cribado = 'COINCIDENCIA_POTENCIAL'
                    UNION ALL
                    SELECT b.cribado_id, 'BENEFICIARIO', b.nombre, b.documento, b.listas_simuladas
                      FROM publicidad.beneficiario_final_socio b
                     WHERE b.socio_comercial_id = e.socio_comercial_id AND b.sustituido_en IS NULL
                       AND b.resultado_cribado = 'COINCIDENCIA_POTENCIAL') x ON TRUE
             WHERE e.estado NOT IN ('APROBADO', 'RECHAZADO')
               AND (?::uuid IS NULL OR x.cribado_id = ?::uuid)
               AND (?::timestamptz IS NULL OR (e.creado_en, x.cribado_id) > (?::timestamptz, ?::uuid))
             ORDER BY e.creado_en, x.cribado_id
             LIMIT ?
            """;

    private static final String PARTICIPACION = """
            SELECT
            """
            + INTERVINO
            + """
                    AS intervino
              FROM publicidad.expediente_kyb_socio e WHERE e.socio_comercial_id = ?::uuid
            """;

    /** {@code soloEsta}: una en particular, o nulo para la pagina que sigue a {@code (despuesDe, despuesDeId)}. */
    public List<CoincidenciaDeSocio> pendientes(
            DSLContext dsl, UUID quienMira, UUID soloEsta, OffsetDateTime despuesDe, UUID despuesDeId, int limite) {
        return dsl.fetch(
                        PENDIENTES, quienMira, quienMira, soloEsta, soloEsta, despuesDe, despuesDe, despuesDeId, limite)
                .map(f -> new CoincidenciaDeSocio(
                        f.get("cribado_id", UUID.class),
                        f.get("socio_id", UUID.class),
                        f.get("razon_social", String.class),
                        "NEGOCIO".equals(f.get("sobre", String.class)),
                        f.get("nombre", String.class),
                        f.get("documento", String.class),
                        f.get("espera_datos", Boolean.class),
                        f.get("intervine", Boolean.class),
                        !Boolean.FALSE.equals(f.get("listas_simuladas", Boolean.class)),
                        f.get("desde", OffsetDateTime.class)));
    }

    /** Si abrio, cargo o envio el expediente. Vacio: ese negocio no tiene expediente. */
    public java.util.Optional<Boolean> intervino(DSLContext dsl, UUID socioId, UUID usuarioId) {
        return dsl.fetchOptional(PARTICIPACION, usuarioId, usuarioId, socioId)
                .map(f -> f.get("intervino", Boolean.class));
    }

    /** Cumplimiento pidio datos: observado con la lista. Una coincidencia ya resuelta, o un expediente resuelto, no se tocan. */
    public int observar(DSLContext dsl, UUID cribadoId, String motivo, OffsetDateTime ahora) {
        return dsl.execute(
                """
                UPDATE publicidad.expediente_kyb_socio e
                   SET estado = 'OBSERVADO', motivo_decision = ?, actualizado_en = ?::timestamptz,
                       version = COALESCE(e.version, 0) + 1
                 WHERE e.estado NOT IN ('APROBADO', 'RECHAZADO')
                   AND ((e.cribado_id = ?::uuid AND e.resultado_cribado = 'COINCIDENCIA_POTENCIAL')
                        OR EXISTS (SELECT 1 FROM publicidad.beneficiario_final_socio b
                                    WHERE b.socio_comercial_id = e.socio_comercial_id AND b.cribado_id = ?::uuid
                                      AND b.sustituido_en IS NULL AND b.resultado_cribado = 'COINCIDENCIA_POTENCIAL'))
                """,
                motivo,
                ahora,
                cribadoId,
                cribadoId);
    }
}
