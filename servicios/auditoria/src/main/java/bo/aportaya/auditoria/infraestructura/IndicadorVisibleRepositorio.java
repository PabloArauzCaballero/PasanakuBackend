package bo.aportaya.auditoria.infraestructura;

import bo.aportaya.auditoria.dominio.Publico;
import bo.aportaya.auditoria.dominio.VisibilidadDeIndicador.YaMostrado;
import java.time.OffsetDateTime;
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
        Set<String> visibles = dsl.fetch(
                        """
                        SELECT DISTINCT k.periodo
                          FROM auditoria.indicador_kpi k
                          JOIN auditoria.indicador_visible v ON v.indicador_kpi_id = k.id AND v.publico = ?
                         WHERE k.codigo = ? AND k.unidad = ? AND k.dimension = 'GLOBAL'
                           AND (k.periodo LIKE ? || '-%' OR ? LIKE k.periodo || '-%')
                        """,
                        publico.name(), codigo, unidad, periodo, periodo)
                .intoSet(0, String.class);
        Set<String> sinDatos = dsl.fetch(
                        """
                        SELECT periodo FROM auditoria.indicador_sin_valor
                         WHERE codigo = ? AND motivo = 'SIN_DATOS' AND (unidad IS NULL OR unidad = ?)
                           AND periodo LIKE ? || '-%'
                        """,
                        codigo, unidad, periodo)
                .intoSet(0, String.class);
        Set<String> adentro = visibles.stream()
                .filter(p -> p.length() > periodo.length())
                .collect(java.util.stream.Collectors.toSet());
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
