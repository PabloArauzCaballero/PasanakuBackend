package bo.aportaya.auditoria.infraestructura;

import bo.aportaya.auditoria.dominio.PublicacionParaLasAreas;
import bo.aportaya.auditoria.dominio.PublicacionParaLasAreas.Mes;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * Lo publicado a las areas ({@code auditoria.indicador_publicado}). Solo agrega, y hay una fila por indicador, unidad y periodo:
 * que no cambie lo garantiza la base.
 */
@Component
public class IndicadorPublicadoRepositorio {

    private static final int DECIMALES = 2;

    /** De a uno por indicador: sus meses llegan por particiones distintas de la cola, y el año se cierra con todos. */
    public void deAUno(DSLContext dsl, String codigo) {
        dsl.execute("SELECT pg_advisory_xact_lock(hashtextextended('auditoria.indicador_publicado:' || ?, 0))", codigo);
    }

    /**
     * Publica los meses de ese indicador que cerraron hace mas de {@code espera} dias, con lo ultimo calculado HASTA ese dia y si
     * tenian el minimo de personas. Lo que se calcula despues no cambia el valor ni la decision: un mes que saliera semanas mas
     * tarde se podria comparar con lo que ya se veia. Mira todos los pendientes y no solo el que llego: si una noche el trabajo
     * no corrio, el mes sale con el proximo mensaje. Un importe sin medir, o con menos de {@code margenMinimo}, no sale.
     */
    public void publicarMeses(
            DSLContext dsl, String codigo, LocalDate hoy, int espera, OffsetDateTime ahora, BigDecimal margenMinimo) {
        dsl.execute(
                """
                INSERT INTO auditoria.indicador_publicado
                       (definicion_indicador_id, codigo, unidad, periodo, valor, casos, publicado_en)
                SELECT u.definicion_indicador_id, u.codigo, u.unidad, u.periodo, u.valor, COALESCE(u.casos, 0), ?::timestamptz
                  FROM (SELECT DISTINCT ON (k.unidad, k.periodo) k.*, d.minimo_casos, h.hasta
                          FROM auditoria.indicador_kpi k
                          JOIN auditoria.definicion_indicador d ON d.id = k.definicion_indicador_id
                         CROSS JOIN LATERAL (
                               SELECT (to_date(k.periodo, 'YYYY-MM') + interval '1 month')::date - 1 + ? AS hasta) h
                         WHERE k.codigo = ? AND k.dimension = 'GLOBAL' AND length(k.periodo) = 7
                           AND (k.calculado_en AT TIME ZONE 'America/La_Paz')::date <= h.hasta
                         ORDER BY k.unidad, k.periodo, k.calculado_en DESC, k.cantidad_correcciones DESC) u
                 WHERE u.minimo_casos > 0 AND NOT u.solo_libro AND u.personas >= u.minimo_casos
                   AND u.hasta < ?
                   AND CASE WHEN u.margen IS NULL THEN u.unidad <> ALL (?::varchar[]) ELSE u.margen >= ? END
                   AND NOT EXISTS (SELECT 1 FROM auditoria.indicador_sin_valor s
                                    WHERE s.codigo = u.codigo AND s.periodo = u.periodo AND s.reconstruible
                                      AND (s.unidad IS NULL OR s.unidad = u.unidad) AND s.calculado_en > u.calculado_en
                                      AND (s.calculado_en AT TIME ZONE 'America/La_Paz')::date <= u.hasta)
                ON CONFLICT DO NOTHING
                """,
                ahora,
                espera,
                codigo,
                hoy,
                IndicadorRepositorio.MONEDAS,
                margenMinimo);
    }

    /** Publica los años cuyos doce meses estan publicados o no tuvieron nada. */
    public void publicarAnios(DSLContext dsl, String codigo, LocalDate hoy, int espera, OffsetDateTime ahora) {
        dsl.fetch(
                        """
                        SELECT DISTINCT p.unidad, left(p.periodo, 4) AS anio
                          FROM auditoria.indicador_publicado p
                         WHERE p.codigo = ? AND length(p.periodo) = 7
                           AND make_date(left(p.periodo, 4)::int, 12, 31) + ? < ?
                           AND NOT EXISTS (SELECT 1 FROM auditoria.indicador_publicado a
                                            WHERE a.codigo = p.codigo AND a.unidad = p.unidad
                                              AND a.periodo = left(p.periodo, 4))
                        """,
                        codigo,
                        espera,
                        hoy)
                .forEach(f -> publicarAnio(dsl, codigo, f.get(0, String.class), f.get(1, String.class), ahora));
    }

    private static void publicarAnio(DSLContext dsl, String codigo, String unidad, String anio, OffsetDateTime ahora) {
        var meses = dsl.fetch(
                """
                SELECT p.valor, p.casos, p.definicion_indicador_id, p.periodo,
                       (SELECT bool_or(k.es_saldo) FROM auditoria.indicador_kpi k
                         WHERE k.codigo = p.codigo AND k.unidad = p.unidad AND k.periodo = p.periodo) AS es_saldo
                  FROM auditoria.indicador_publicado p
                 WHERE p.codigo = ? AND p.unidad = ? AND p.periodo LIKE ? || '-%'
                 ORDER BY p.periodo
                """,
                codigo, unidad, anio);
        long sinNada = dsl.fetchSingle(
                        """
                        SELECT count(DISTINCT s.periodo) FROM auditoria.indicador_sin_valor s
                         WHERE s.codigo = ? AND s.motivo = 'SIN_DATOS' AND s.periodo LIKE ? || '-__'
                           AND (s.unidad IS NULL OR s.unidad = ?)
                           AND NOT EXISTS (SELECT 1 FROM auditoria.indicador_kpi k
                                            WHERE k.codigo = s.codigo AND k.periodo = s.periodo AND k.unidad = ?
                                              AND k.dimension = 'GLOBAL'
                                              AND NOT (s.reconstruible AND s.calculado_en > k.calculado_en))
                           AND NOT EXISTS (SELECT 1 FROM auditoria.indicador_publicado p
                                            WHERE p.codigo = s.codigo AND p.periodo = s.periodo AND p.unidad = ?)
                        """,
                        codigo,
                        anio,
                        unidad,
                        unidad,
                        unidad)
                .get(0, Long.class);
        boolean unaFormula =
                meses.intoSet("definicion_indicador_id", UUID.class).size() == 1;
        boolean esSaldo = Boolean.TRUE.equals(meses.getLast().get("es_saldo", Boolean.class));
        boolean cerro = !esSaldo || meses.getLast().get("periodo", String.class).endsWith("-12");
        if (meses.size() + sinNada != 12 || !unaFormula || !cerro) {
            return;
        }
        List<Mes> publicados = meses.map(f -> new Mes(f.get("valor", BigDecimal.class), f.get("casos", Long.class)));
        Mes total =
                PublicacionParaLasAreas.delAnio(publicados, IndicadorRepositorio.esImporte(unidad), esSaldo, DECIMALES);
        dsl.execute(
                """
                INSERT INTO auditoria.indicador_publicado
                       (definicion_indicador_id, codigo, unidad, periodo, valor, casos, publicado_en)
                VALUES (?, ?, ?, ?, ?, ?, ?::timestamptz)
                ON CONFLICT DO NOTHING
                """,
                meses.getLast().get("definicion_indicador_id", UUID.class),
                codigo,
                unidad,
                anio,
                total.valor(),
                total.casos(),
                ahora);
    }
}
