package bo.aportaya.publicidad.socios.infraestructura;

import bo.aportaya.publicidad.socios.dominio.CoincidenciaDeSocio;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/** Las coincidencias en listas que esperan a cumplimiento y quien intervino en cada expediente (E7, CU-143). */
@Component
public class CoincidenciasRepositorio {

    private static final String INTERVINO =
            """
            (e.abierto_por = ?::uuid
             OR EXISTS (SELECT 1 FROM publicidad.actuacion_expediente_kyb a
                         WHERE a.socio_comercial_id = e.socio_comercial_id AND a.realizada_por = ?::uuid
                           AND a.tipo <> 'DECISION')
             OR publicidad.es_parte_del_negocio(e.socio_comercial_id, ?::uuid))
            """;

    /** Sin resolver, o confirmadas que siguen frenando, con control o por aclarar. Tambien las de quien ya no es dueno ni representante (R-PUB-35). */
    private static final String ABIERTAS =
            """
            SELECT c.cribado_id, c.sobre, c.nombre, c.documento, c.listas_simuladas, c.resultado, s.id AS socio_id,
                   s.razon_social, e.motivo_decision IS NOT NULL AS espera_datos, c.creado_en AS desde,
            """
                    + INTERVINO
                    + """
                    AS intervine, coalesce(c.resuelto_por = ?::uuid, FALSE) AS la_confirme, c.por_aclarar
              FROM (SELECT cribado_id, socio_comercial_id, sobre, nombre, documento, listas_simuladas, resultado, resuelto_por,
                           creado_en, FALSE AS por_aclarar
                      FROM publicidad.cribado_de_socio
                     WHERE resultado = 'COINCIDENCIA_POTENCIAL' OR (resultado = 'CONFIRMADA' AND liberado_en IS NULL)
                    UNION ALL
                    SELECT m.cribado_id, m.socio_comercial_id, 'NEGOCIO', n.razon_social, n.numero_documento, FALSE,
                           'CONFIRMADA', m.confirmada_por, m.recibida_en, TRUE
                      FROM publicidad.coincidencia_por_aclarar m
                      JOIN publicidad.socio_comercial n ON n.id = m.socio_comercial_id
                     WHERE m.estado = 'ABIERTA') c
              JOIN publicidad.expediente_kyb_socio e ON e.socio_comercial_id = c.socio_comercial_id
              JOIN publicidad.socio_comercial s ON s.id = c.socio_comercial_id
             WHERE e.estado <> 'RECHAZADO'
               AND (?::text IS NULL OR c.resultado = ?)
               AND (?::uuid IS NULL OR c.cribado_id = ?::uuid)
               AND (?::timestamptz IS NULL OR (c.creado_en, c.cribado_id) > (?::timestamptz, ?::uuid))
             ORDER BY c.creado_en, c.cribado_id, c.por_aclarar DESC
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

    /** La pagina que sigue a {@code (despuesDe, despuesDeId)}: las que esperan una decision, o las que frenan. */
    public List<CoincidenciaDeSocio> pagina(
            DSLContext dsl, UUID quienMira, boolean frenan, OffsetDateTime despuesDe, UUID despuesDeId, int limite) {
        return leer(
                dsl, quienMira, frenan ? "CONFIRMADA" : "COINCIDENCIA_POTENCIAL", null, despuesDe, despuesDeId, limite);
    }

    public java.util.Optional<CoincidenciaDeSocio> una(DSLContext dsl, UUID quienMira, UUID cribadoId) {
        return leer(dsl, quienMira, null, cribadoId, null, null, 1).stream().findFirst();
    }

    private static List<CoincidenciaDeSocio> leer(
            DSLContext dsl,
            UUID quienMira,
            String resultado,
            UUID soloEsta,
            OffsetDateTime despuesDe,
            UUID despuesDeId,
            int limite) {
        return dsl.fetch(
                        ABIERTAS,
                        quienMira,
                        quienMira,
                        quienMira,
                        quienMira,
                        resultado,
                        resultado,
                        soloEsta,
                        soloEsta,
                        despuesDe,
                        despuesDe,
                        despuesDeId,
                        limite)
                .map(f -> new CoincidenciaDeSocio(
                        f.get("cribado_id", UUID.class),
                        f.get("socio_id", UUID.class),
                        f.get("razon_social", String.class),
                        "NEGOCIO".equals(f.get("sobre", String.class)),
                        f.get("nombre", String.class),
                        f.get("documento", String.class),
                        "CONFIRMADA".equals(f.get("resultado", String.class)),
                        f.get("por_aclarar", Boolean.class),
                        f.get("espera_datos", Boolean.class),
                        f.get("intervine", Boolean.class),
                        f.get("la_confirme", Boolean.class),
                        !Boolean.FALSE.equals(f.get("listas_simuladas", Boolean.class)),
                        f.get("desde", OffsetDateTime.class)));
    }

    /** Si abrio, cargo o envio el expediente, o es parte del negocio. Vacio: ese negocio no tiene expediente. */
    public java.util.Optional<Boolean> intervino(DSLContext dsl, UUID socioId, UUID usuarioId) {
        return dsl.fetchOptional(PARTICIPACION, usuarioId, usuarioId, usuarioId, socioId)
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
                   AND EXISTS (SELECT 1 FROM publicidad.cribado_de_socio c
                                WHERE c.socio_comercial_id = e.socio_comercial_id AND c.cribado_id = ?::uuid
                                  AND c.resultado = 'COINCIDENCIA_POTENCIAL')
                """,
                motivo,
                ahora,
                cribadoId);
    }
}
