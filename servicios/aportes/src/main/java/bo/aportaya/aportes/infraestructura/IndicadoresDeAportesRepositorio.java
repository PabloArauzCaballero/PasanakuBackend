package bo.aportaya.aportes.infraestructura;

import java.math.BigDecimal;
import java.time.LocalDate;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Repository;

/**
 * Tableros · la mora y lo cobrado tarde. Es de {@code aportes} y no del mayor: una obligacion vencida es una cuenta por
 * cobrar que todavia no movio dinero, y el pago tardio solo se distingue del puntual mirando la fecha de gracia de la
 * obligacion. Fechas en hora de La Paz; solo aportes periodicos en la moneda pedida.
 */
@Repository
public class IndicadoresDeAportesRepositorio {

    public record Suma(BigDecimal total, long casos) {}

    public record Tasa(long enMora, long exigibles) {}

    /** De las obligaciones cuya gracia vencio en el rango, cuantas no estaban pagadas al vencer. */
    public Tasa mora(DSLContext dsl, LocalDate desde, LocalDate hasta, String moneda) {
        Record r = dsl.fetchOne(
                """
                SELECT count(*) FILTER (WHERE fecha_pago_efectivo IS NULL
                                           OR (fecha_pago_efectivo AT TIME ZONE 'America/La_Paz')::date > fecha_fin_gracia),
                       count(*)
                  FROM aportes.obligacion_aporte
                 WHERE tipo = 'APORTE_PERIODICO' AND moneda = ?
                   AND estado NOT IN ('ANULADO', 'EXONERADO')
                   AND fecha_fin_gracia BETWEEN ? AND ?
                """,
                moneda,
                desde,
                hasta);
        return new Tasa(r.get(0, Long.class), r.get(1, Long.class));
    }

    /** El saldo vencido y sin cubrir HOY: es foto del estado actual, no se reconstruye hacia atras. */
    public Suma dineroEnMora(DSLContext dsl, LocalDate al, String moneda) {
        return suma(dsl.fetchOne(
                """
                SELECT COALESCE(SUM(saldo_pendiente), 0), count(*)
                  FROM aportes.obligacion_aporte
                 WHERE tipo = 'APORTE_PERIODICO' AND moneda = ? AND saldo_pendiente > 0
                   AND fecha_fin_gracia < ?
                   AND estado NOT IN ('ANULADO', 'EXONERADO', 'CONDONADO', 'PAGADO', 'CUBIERTO_POR_GARANTIA')
                """,
                moneda,
                al));
    }

    /**
     * Lo acreditado en el rango sobre obligaciones cuya gracia ya habia vencido: pago tarde de quien debia. Un pago reversado resta
     * el dia en que se reverso, y no cambia el dia en que entro.
     */
    public Suma cobradoTarde(DSLContext dsl, LocalDate desde, LocalDate hasta, String moneda) {
        return suma(dsl.fetchOne(
                """
                SELECT COALESCE(SUM(x.monto), 0), count(*)
                  FROM (SELECT p.id, p.monto, (COALESCE(p.fecha_hora_acreditacion, p.fecha_hora_pago)
                                                AT TIME ZONE 'America/La_Paz')::date AS dia
                          FROM aportes.pago p
                        UNION ALL
                        SELECT p.id, -p.monto, (h.fecha_hora AT TIME ZONE 'America/La_Paz')::date
                          FROM aportes.pago p JOIN aportes.historial_estado_pago h ON h.pago_id = p.id
                         WHERE h.estado_nuevo IN ('REVERSADO', 'ANULADO')) x
                  JOIN aportes.pago p ON p.id = x.id
                  JOIN aportes.obligacion_aporte o ON o.id = p.obligacion_id
                 WHERE p.moneda = ? AND o.tipo = 'APORTE_PERIODICO' AND x.dia BETWEEN ? AND ?
                   AND (p.estado = 'ACREDITADO' OR EXISTS (SELECT 1 FROM aportes.historial_estado_pago h
                                                            WHERE h.pago_id = p.id AND h.estado_nuevo = 'ACREDITADO'))
                   AND (COALESCE(p.fecha_hora_acreditacion, p.fecha_hora_pago) AT TIME ZONE 'America/La_Paz')::date
                       > o.fecha_fin_gracia
                """,
                moneda,
                desde,
                hasta));
    }

    /** Participaciones cuyo PRIMER aporte periodico acreditado cae en el rango (paso 4 del embudo comercial). */
    public long primerAporte(DSLContext dsl, LocalDate desde, LocalDate hasta) {
        return dsl.fetchOne(
                        """
                        SELECT count(*) FROM (
                            SELECT o.participante_id,
                                   min(COALESCE(p.fecha_hora_acreditacion, p.fecha_hora_pago)) AS primero
                              FROM aportes.pago p JOIN aportes.obligacion_aporte o ON o.id = p.obligacion_id
                             WHERE COALESCE((SELECT h.estado_nuevo FROM aportes.historial_estado_pago h WHERE h.pago_id = p.id
                                  ORDER BY h.fecha_hora DESC, h.id DESC LIMIT 1), p.estado) = 'ACREDITADO' AND o.tipo = 'APORTE_PERIODICO'
                             GROUP BY o.participante_id) x
                         WHERE (x.primero AT TIME ZONE 'America/La_Paz')::date BETWEEN ? AND ?
                        """,
                        desde,
                        hasta)
                .get(0, Long.class);
    }

    private static Suma suma(Record r) {
        return new Suma(r.get(0, BigDecimal.class), r.get(1, Long.class));
    }
}
