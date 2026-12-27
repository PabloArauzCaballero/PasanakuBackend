package bo.aportaya.erp.infraestructura;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.jooq.DSLContext;

/**
 * Las tres escrituras del cierre de un mes (R-CTB-17): tomarlo, soltarlo y sellarlo.
 *
 * <p>Cada una lleva su precondicion en el {@code WHERE}: cero filas quiere decir que otro cierre se adelanto.
 */
public class CierreDelPeriodoRepositorio {

    /** Desde aca el mes no recibe asientos. Un mes que quedo EN_CIERRE por una caida se vuelve a tomar. */
    public boolean tomar(DSLContext dsl, UUID periodoId, UUID intento) {
        return dsl.execute(
                        """
                UPDATE erp.periodo_contable SET estado = 'EN_CIERRE', cierre_en_curso = ?
                 WHERE id = ? AND estado IN ('ABIERTO', 'EN_CIERRE')
                """,
                        intento,
                        periodoId)
                == 1;
    }

    /** Devuelve el mes a ABIERTO, solo si lo sigue teniendo este intento. */
    public void soltar(DSLContext dsl, UUID periodoId, UUID intento) {
        dsl.execute(
                """
                UPDATE erp.periodo_contable SET estado = 'ABIERTO', cierre_en_curso = NULL
                 WHERE id = ? AND estado = 'EN_CIERRE' AND cierre_en_curso = ?
                """,
                periodoId,
                intento);
    }

    /** Bloquea la fila y dice si este intento la sigue teniendo: unos totales leidos por otro intento no se sellan. */
    public boolean sigueTomado(DSLContext dsl, UUID periodoId, UUID intento) {
        return dsl.fetchOne(
                        """
                SELECT 1 FROM erp.periodo_contable
                 WHERE id = ? AND estado = 'EN_CIERRE' AND cierre_en_curso = ? FOR UPDATE
                """,
                        periodoId,
                        intento)
                != null;
    }

    /**
     * Deja la constancia y cierra el mes. La constancia es append-only (R-AUD-01) y unica por periodo: ni se guarda una
     * segunda ni se corrige la que hay. Un cierre que se puede repetir no congela nada.
     */
    public UUID sellar(
            DSLContext dsl,
            UUID periodoId,
            UUID cerradoPor,
            BigDecimal totalDebe,
            BigDecimal totalHaber,
            String observaciones,
            OffsetDateTime ahora) {
        UUID id = UUID.randomUUID();
        dsl.execute(
                """
                INSERT INTO erp.cierre_periodo_contable
                    (id, periodo_contable_id, cerrado_en, cerrado_por, total_debe, total_haber, diferencia, observaciones)
                VALUES (?, ?, ?::timestamptz, ?, ?, ?, ?, ?)
                """,
                id,
                periodoId,
                ahora,
                cerradoPor,
                totalDebe,
                totalHaber,
                totalDebe.subtract(totalHaber),
                observaciones);
        dsl.execute(
                "UPDATE erp.periodo_contable SET estado = 'CERRADO', cierre_en_curso = NULL WHERE id = ?", periodoId);
        return id;
    }
}
