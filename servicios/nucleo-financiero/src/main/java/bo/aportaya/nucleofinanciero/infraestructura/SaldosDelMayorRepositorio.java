package bo.aportaya.nucleofinanciero.infraestructura;

import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Periodo;
import bo.aportaya.plataforma.dominio.PeriodoDeTablero;
import bo.aportaya.plataforma.mensajeria.PersonasDetras;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Repository;

/**
 * Tableros · los saldos del MAYOR al cierre de un dia, y lo que espera en tesoreria. Un saldo suma tambien los contra-asientos:
 * se escriben {@code REVERSADO} y el original sigue {@code CONFIRMADO} (CU-24), asi que mirar solo los confirmados contaria
 * dos veces lo devuelto. Como el contra-asiento lleva su propia fecha, el saldo de un dia pasado no cambia.
 */
@Repository
public class SaldosDelMayorRepositorio {

    /** Un saldo y cuantos asientos lo formaron. Sin ninguno, no hay saldo que mostrar. */
    public record Saldo(Dinero monto, long asientos) {}

    /** El saldo conjunto de esas cuentas, con el signo de la naturaleza de cada una. */
    public Saldo al(DSLContext dsl, LocalDate dia, Moneda moneda, String... cuentas) {
        Record r = dsl.fetchSingle(
                """
                SELECT COALESCE(SUM(CASE WHEN c.naturaleza = 'DEUDORA' THEN m.debe - m.haber ELSE m.haber - m.debe END), 0),
                       count(DISTINCT a.id)
                  FROM nucleo_financiero.movimiento_contable m
                  JOIN nucleo_financiero.cuenta_contable c ON c.id = m.cuenta_id
                  JOIN nucleo_financiero.asiento_contable a ON a.id = m.asiento_id AND a.estado <> 'BORRADOR'
                 WHERE c.codigo = ANY(?::varchar[]) AND m.moneda = ?
                   AND (a.fecha AT TIME ZONE 'America/La_Paz')::date <= ?
                """,
                cuentas,
                moneda.name(),
                dia);
        return new Saldo(Dinero.de(r.get(0, BigDecimal.class), moneda), r.get(1, Long.class));
    }

    /**
     * Las personas que cambiaron ese saldo en el periodo, y como tope las que tienen dinero hoy (ADR-098). Una transferencia
     * entre dos personas no cambia el total: contarla taparia a la unica que recargo.
     */
    public PersonasDetras personas(
            DSLContext dsl, PeriodoDeTablero periodo, Moneda moneda, int minimo, String... cuentas) {
        PersonasDetras loMovieron = PersonasDetras.contar(
                dsl,
                periodo,
                minimo,
                DSL.resultQuery(
                        """
                        WITH cambios AS (
                            SELECT a.id, a.origen_id, (a.fecha AT TIME ZONE 'America/La_Paz')::date AS dia
                              FROM nucleo_financiero.asiento_contable a
                              JOIN nucleo_financiero.movimiento_contable m ON m.asiento_id = a.id AND m.moneda = ?
                              JOIN nucleo_financiero.cuenta_contable cc ON cc.id = m.cuenta_id
                             WHERE a.estado <> 'BORRADOR' AND cc.codigo = ANY(?::varchar[])
                               AND (a.fecha AT TIME ZONE 'America/La_Paz')::date BETWEEN ? AND ?
                             GROUP BY a.id
                            HAVING SUM(m.debe) <> SUM(m.haber))
                        SELECT x.dia, c.usuario_id
                          FROM cambios x
                          JOIN nucleo_financiero.transaccion_billetera t ON t.id = x.origen_id OR t.asiento_contable_id = x.id
                          JOIN nucleo_financiero.movimiento_billetera b ON b.transaccion_id = t.id
                          JOIN nucleo_financiero.cuenta_billetera c ON c.id = b.cuenta_billetera_id
                        """,
                        moneda.name(),
                        cuentas,
                        periodo.rango().inicio(),
                        periodo.rango().fin()));
        long tienenSaldo = dsl.fetchSingle(
                        """
                        SELECT count(DISTINCT usuario_id) FROM nucleo_financiero.cuenta_billetera
                         WHERE usuario_id IS NOT NULL AND moneda = ? AND saldo_total > 0
                        """,
                        moneda.name())
                .get(0, Long.class);
        return PersonasDetras.deSaldo(loMovieron, tienenSaldo);
    }

    /** Retiros pedidos y todavia no pagados, HOY: es una foto, el estado de ayer no queda guardado. */
    public long retirosPendientes(DSLContext dsl) {
        return dsl.fetchSingle(
                        """
                        SELECT count(*) FROM nucleo_financiero.orden_retiro
                         WHERE estado IN ('PENDIENTE', 'AUTORIZADA', 'EN_PROCESO')
                        """)
                .get(0, Long.class);
    }

    /** Lo que el proveedor de pagos informo distinto de lo nuestro, por el dia en que se detecto. */
    public long diferenciasConProveedor(DSLContext dsl, Periodo periodo) {
        return dsl.fetchSingle(
                        """
                        SELECT count(*) FROM nucleo_financiero.discrepancia_proveedor
                         WHERE (detectada_en AT TIME ZONE 'America/La_Paz')::date BETWEEN ? AND ?
                        """,
                        periodo.inicio(),
                        periodo.fin())
                .get(0, Long.class);
    }
}
