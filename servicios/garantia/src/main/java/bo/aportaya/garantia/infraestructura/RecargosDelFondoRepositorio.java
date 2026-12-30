package bo.aportaya.garantia.infraestructura;

import java.math.BigDecimal;
import java.util.UUID;
import org.jooq.DSLContext;

/** Cuanto de lo que entro al fondo son recargos por atraso que siguen en pie (sin los reversados ni reembolsados). */
public class RecargosDelFondoRepositorio {

    public BigDecimal netos(DSLContext dsl, UUID fondoId) {
        // SQL-SEGURO: literal de texto, `?` con bind real, sin entrada interpolada.
        return dsl.fetchSingle(
                        """
                        SELECT COALESCE(SUM(CASE WHEN tipo = 'RECARGO_MORA' THEN monto ELSE -monto END), 0)
                          FROM garantia.movimiento_fondo
                         WHERE fondo_id = ?
                           AND (tipo = 'RECARGO_MORA' OR (tipo = 'AJUSTE_CONTABLE'
                                AND referencia_tipo IN ('REVERSO_TRANSACCION', 'REEMBOLSO')))
                        """,
                        fondoId)
                .get(0, BigDecimal.class);
    }
}
