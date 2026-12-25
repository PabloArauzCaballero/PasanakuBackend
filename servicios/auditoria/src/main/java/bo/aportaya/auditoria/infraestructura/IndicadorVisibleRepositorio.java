package bo.aportaya.auditoria.infraestructura;

import bo.aportaya.auditoria.dominio.Publico;
import bo.aportaya.auditoria.dominio.VisibilidadDeIndicador.Medida;
import bo.aportaya.auditoria.dominio.VisibilidadDeIndicador.YaMostrado;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/** Que valor se le muestra a quien, y desde cuando ({@code auditoria.indicador_visible}). Solo agrega. */
@Component
public class IndicadorVisibleRepositorio {

    /**
     * Las decisiones de un indicador van de a una: el mes y sus dias llegan por particiones distintas de la cola, y dos
     * decisiones a la vez no se verian entre si.
     */
    public void deAUno(DSLContext dsl, String codigo) {
        dsl.execute("SELECT pg_advisory_xact_lock(hashtextextended('auditoria.indicador_visible:' || ?, 0))", codigo);
    }

    public YaMostrado yaMostrado(DSLContext dsl, String codigo, String unidad, String periodo, Publico publico) {
        // De cada periodo, lo ultimo que ese publico VIO: una correccion que no se le mostro no cuenta.
        Map<String, Medida> visibles = new HashMap<>();
        dsl.fetch(
                        """
                        SELECT DISTINCT ON (k.periodo) k.periodo, k.valor, COALESCE(k.casos, 0) AS casos
                          FROM auditoria.indicador_kpi k
                          JOIN auditoria.indicador_visible v ON v.indicador_kpi_id = k.id AND v.publico = ?
                         WHERE k.codigo = ? AND k.unidad = ? AND k.dimension = 'GLOBAL'
                           AND (k.periodo LIKE ? || '-%' OR ? LIKE k.periodo || '-%')
                         ORDER BY k.periodo, k.calculado_en DESC, k.cantidad_correcciones DESC
                        """,
                        publico.name(), codigo, unidad, periodo, periodo)
                .forEach(f -> visibles.put(
                        f.get(0, String.class), new Medida(f.get(1, BigDecimal.class), f.get(2, Long.class))));
        // «Sin datos» solo sirve si es de esta moneda y sigue siendo cierto: el valor pudo llegar despues, y quedar
        // oculto.
        Set<String> sinDatos = dsl.fetch(
                        """
                        SELECT s.periodo FROM auditoria.indicador_sin_valor s
                         WHERE s.codigo = ? AND s.motivo = 'SIN_DATOS' AND s.periodo LIKE ? || '-%'
                           AND (s.unidad IS NULL OR s.unidad = ?)
                           AND NOT EXISTS (SELECT 1 FROM auditoria.indicador_kpi k
                                            WHERE k.codigo = s.codigo AND k.periodo = s.periodo AND k.unidad = ?
                                              AND k.dimension = 'GLOBAL'
                                              AND NOT (s.reconstruible AND s.calculado_en > k.calculado_en))
                        """,
                        codigo, periodo, unidad, unidad)
                .intoSet(0, String.class);
        Map<String, Medida> adentro = new HashMap<>(visibles);
        adentro.keySet().removeIf(p -> p.length() <= periodo.length());
        return new YaMostrado(adentro, sinDatos, adentro.size() < visibles.size());
    }

    public boolean seMuestra(DSLContext dsl, UUID indicadorKpiId, Publico publico) {
        return dsl.fetchSingle(
                        "SELECT EXISTS (SELECT 1 FROM auditoria.indicador_visible WHERE indicador_kpi_id = ? AND publico = ?)",
                        indicadorKpiId,
                        publico.name())
                .get(0, Boolean.class);
    }

    public void mostrar(DSLContext dsl, UUID indicadorKpiId, Publico publico, OffsetDateTime desde) {
        dsl.execute(
                """
                INSERT INTO auditoria.indicador_visible (indicador_kpi_id, publico, visible_desde)
                VALUES (?, ?, ?::timestamptz)
                ON CONFLICT DO NOTHING
                """,
                indicadorKpiId,
                publico.name(),
                desde);
    }
}
