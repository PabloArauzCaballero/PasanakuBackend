package bo.aportaya.auditoria.infraestructura;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * {@code auditoria.indicador_en_curso}: las cantidades del mes abierto, una fila por indicador, unidad y periodo que se
 * actualiza en el lugar. Metas, avisos, series y variaciones no la leen.
 */
@Component
public class IndicadorEnCursoRepositorio {

    /** Una cantidad provisoria, con la definicion vigente que la explica. */
    public record Fila(
            String codigo,
            String nombre,
            BigDecimal valor,
            String unidad,
            int casos,
            String familia,
            String duenoFamilia,
            String definicionVersion,
            int minimoCasos,
            OffsetDateTime calculadoEn) {}

    /** Manda el calculo mas nuevo: uno atrasado que llega despues no pisa. */
    public void guardar(
            DSLContext dsl,
            String codigo,
            String nombre,
            String unidad,
            String periodo,
            BigDecimal valor,
            long casos,
            OffsetDateTime calculadoEn) {
        dsl.execute(
                """
                INSERT INTO auditoria.indicador_en_curso AS actual
                       (codigo, nombre, unidad, periodo, valor, casos, calculado_en)
                VALUES (?, ?, ?, ?, ?, ?, ?::timestamptz)
                ON CONFLICT (codigo, unidad, periodo) DO UPDATE
                   SET nombre = excluded.nombre, valor = excluded.valor, casos = excluded.casos,
                       calculado_en = excluded.calculado_en
                 WHERE actual.calculado_en < excluded.calculado_en
                """,
                codigo,
                nombre,
                unidad,
                periodo,
                valor,
                Math.toIntExact(casos),
                calculadoEn);
    }

    /** Las del periodo, por codigo, cada una con la definicion vigente en {@code ahora}; sin definicion no sale. */
    public List<Fila> delPeriodo(DSLContext dsl, String periodo, OffsetDateTime ahora) {
        return dsl.fetch(
                        """
                        SELECT DISTINCT ON (e.codigo, e.unidad)
                               e.codigo, e.nombre, e.valor, e.unidad, e.casos, e.calculado_en,
                               d.familia, d.dueno_familia, d.version, d.minimo_casos
                          FROM auditoria.indicador_en_curso e
                          JOIN auditoria.definicion_indicador d
                            ON d.codigo = e.codigo AND d.vigente_desde <= ?::timestamptz
                           AND (d.vigente_hasta IS NULL OR d.vigente_hasta > ?::timestamptz)
                         WHERE e.periodo = ?
                         ORDER BY e.codigo, e.unidad, d.vigente_desde DESC, length(d.version) DESC, d.version DESC
                        """,
                        ahora,
                        ahora,
                        periodo)
                .map(f -> new Fila(
                        f.get("codigo", String.class),
                        f.get("nombre", String.class),
                        f.get("valor", BigDecimal.class),
                        f.get("unidad", String.class),
                        f.get("casos", Integer.class),
                        f.get("familia", String.class),
                        f.get("dueno_familia", String.class),
                        f.get("version", String.class),
                        f.get("minimo_casos", Integer.class),
                        f.get("calculado_en", OffsetDateTime.class)));
    }
}
