package bo.aportaya.cumplimiento.cribados.infraestructura;

import bo.aportaya.cumplimiento.cribados.dominio.CribadoDePersona;
import bo.aportaya.cumplimiento.cribados.dominio.CribadoDePersona.Situacion;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Repository;

/** La bandeja y el detalle de los cribados de personas. Lo propio y lo de quien tiene parte no aparece (R-UIF-26). */
@Repository
public class CribadosDePersonasRepositorio {

    /** De la mas vieja a la mas nueva: lo que mas espero, primero. */
    public List<CribadoDePersona> bandeja(
            DSLContext dsl,
            Situacion situacion,
            Optional<OffsetDateTime> despuesDe,
            Optional<UUID> despuesDeId,
            int limite) {
        return dsl.fetch(
                        """
                        SELECT * FROM (
                          SELECT c.id, c.tipo_contraparte, c.usuario_id, c.resultado, c.fuerza, c.documento_comparado, c.coincidencias,
                                 c.versiones_listas, c.creado_en, c.resuelto_en, c.resuelto_por, c.fundamento, f.id IS NOT NULL AS frenada,
                                 CASE WHEN c.resultado = 'COINCIDENCIA_POTENCIAL' THEN 'POR_RESOLVER'
                                      WHEN c.resultado = 'DESCARTADA' AND f.id IS NOT NULL THEN 'POR_LIBERAR'
                                      ELSE 'CERRADO' END AS situacion
                            FROM cumplimiento.cribado_contraparte c
                            LEFT JOIN cumplimiento.freno_de_salidas f ON f.origen_id = c.id AND f.liberado_en IS NULL
                           WHERE c.tipo_contraparte IN ('PERSONA_NATURAL', 'BENEFICIARIO_FINAL') AND c.coincidencias > 0) x
                         WHERE x.situacion = ? AND (?::timestamptz IS NULL OR (x.creado_en, x.id) > (?::timestamptz, ?::uuid))
                         ORDER BY x.creado_en, x.id LIMIT ?
                        """,
                        situacion.name(),
                        despuesDe.orElse(null),
                        despuesDe.orElse(null),
                        despuesDeId.orElse(null),
                        limite)
                .map(CribadosDePersonasRepositorio::fila);
    }

    public Optional<CribadoDePersona> ver(DSLContext dsl, UUID cribadoId) {
        return dsl.fetchOptional(
                        """
                        SELECT c.id, c.tipo_contraparte, c.usuario_id, c.resultado, c.fuerza, c.documento_comparado, c.coincidencias,
                               c.versiones_listas, c.creado_en, c.resuelto_en, c.resuelto_por, c.fundamento, f.id IS NOT NULL AS frenada,
                               CASE WHEN c.resultado = 'COINCIDENCIA_POTENCIAL' THEN 'POR_RESOLVER'
                                    WHEN c.resultado = 'DESCARTADA' AND f.id IS NOT NULL THEN 'POR_LIBERAR'
                                    ELSE 'CERRADO' END AS situacion
                          FROM cumplimiento.cribado_contraparte c
                          LEFT JOIN cumplimiento.freno_de_salidas f ON f.origen_id = c.id AND f.liberado_en IS NULL
                         WHERE c.id = ? AND c.tipo_contraparte IN ('PERSONA_NATURAL', 'BENEFICIARIO_FINAL')
                        """,
                        cribadoId)
                .map(CribadosDePersonasRepositorio::fila);
    }

    private static CribadoDePersona fila(Record f) {
        return new CribadoDePersona(
                f.get("id", UUID.class),
                f.get("tipo_contraparte", String.class),
                f.get("usuario_id", UUID.class),
                Situacion.valueOf(f.get("situacion", String.class)),
                f.get("resultado", String.class),
                Optional.ofNullable(f.get("fuerza", String.class)),
                Boolean.TRUE.equals(f.get("documento_comparado", Boolean.class)),
                f.get("coincidencias", Integer.class),
                f.get("versiones_listas", String.class),
                f.get("frenada", Boolean.class),
                f.get("creado_en", OffsetDateTime.class),
                Optional.ofNullable(f.get("resuelto_en", OffsetDateTime.class)),
                Optional.ofNullable(f.get("resuelto_por", UUID.class)),
                Optional.ofNullable(f.get("fundamento", String.class)));
    }
}
