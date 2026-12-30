package bo.aportaya.nucleofinanciero.infraestructura;

import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Periodo;
import bo.aportaya.plataforma.mensajeria.PersonasDetras;
import java.math.BigDecimal;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Repository;

/**
 * Tableros · los totales del MAYOR (regla 91.1.5: el saldo nunca es una suma ad-hoc sobre pagos). Cada importe sale de
 * {@code movimiento_contable} de asientos confirmados y sus reversos; el tipo de operacion lo da la transaccion de billetera a la que
 * apunta el asiento. El dia es el de La Paz.
 */
@Repository
public class IndicadoresDelMayorRepositorio {

    /** Un total con cuantos casos lo sostienen. */
    public record Total(Dinero total, long casos) {}

    /**
     * Lo movido por las transacciones de un tipo, en el periodo. Un reverso (CU-14) resta el dia en que OCURRE, con la fecha de
     * su contra-asiento, y no cambia el dia de la operacion: es como lo cuenta el libro, y lo ya publicado queda como estaba.
     * Un reverso que no movio plata no resta; lo que se va recuperando (CU-245) si, el dia en que se asienta. Lo que la empresa asumio
     * como perdida no: esa plata no volvio.
     */
    public Total porTipoDeTransaccion(DSLContext dsl, String tipo, Periodo periodo, Moneda moneda) {
        org.jooq.Record r = dsl.fetchSingle(
                """
                WITH suyos AS (
                    SELECT a.id, a.id AS original, 1 AS signo, a.fecha
                      FROM nucleo_financiero.transaccion_billetera t
                      JOIN nucleo_financiero.asiento_contable a ON a.origen_id = t.id AND a.estado = 'CONFIRMADO'
                     WHERE t.tipo = ? AND t.estado IN ('APLICADA', 'REVERSADA'))
                SELECT COALESCE(SUM(x.signo * m.debe), 0), count(DISTINCT x.id)
                  FROM (SELECT id, signo, fecha FROM suyos
                        UNION ALL
                        SELECT c.id, -1, c.fecha FROM suyos s
                          JOIN nucleo_financiero.asiento_contable c ON c.asiento_reversa_id = s.id
                        UNION ALL
                        SELECT e.id, CASE a.tipo WHEN 'CORRECCION' THEN 1 ELSE -1 END, e.fecha
                          FROM nucleo_financiero.acto_de_restitucion a
                          JOIN nucleo_financiero.reverso_transaccion r ON r.id = a.reverso_transaccion_id
                          JOIN nucleo_financiero.transaccion_billetera t ON t.id = r.transaccion_original_id AND t.tipo = ?
                          JOIN nucleo_financiero.asiento_contable e ON e.id = a.asiento_id
                          LEFT JOIN nucleo_financiero.acto_de_restitucion c ON c.id = a.corrige_id
                         WHERE a.estado = 'AUTORIZADO' AND COALESCE(c.tipo, a.tipo) IN ('RECUPERADA', 'PAGO')) x
                  JOIN nucleo_financiero.movimiento_contable m ON m.asiento_id = x.id AND m.moneda = ?
                 WHERE (x.fecha AT TIME ZONE 'America/La_Paz')::date BETWEEN ? AND ?
                """,
                tipo,
                tipo,
                moneda.name(),
                periodo.inicio(),
                periodo.fin());
        return new Total(Dinero.de(r.get(0, BigDecimal.class), moneda), r.get(1, Long.class));
    }

    /**
     * Las dueñas de las billeteras que movio cada una de esas transacciones en el periodo y cuanto, sin las que se reversaron
     * dentro de el ({@link PersonasDetras}).
     */
    public PersonasDetras personasPorTipo(DSLContext dsl, String tipo, Periodo periodo, Moneda moneda) {
        return PersonasDetras.deImportes(
                dsl,
                DSL.resultQuery(
                        """
                        SELECT u.usuario_id, i.monto
                          FROM nucleo_financiero.transaccion_billetera t
                          JOIN nucleo_financiero.asiento_contable a ON a.origen_id = t.id AND a.estado = 'CONFIRMADO'
                          JOIN LATERAL (SELECT SUM(m.debe) AS monto FROM nucleo_financiero.movimiento_contable m
                                         WHERE m.asiento_id = a.id AND m.moneda = ?) i ON i.monto > 0
                          LEFT JOIN LATERAL (SELECT DISTINCT c.usuario_id FROM nucleo_financiero.movimiento_billetera b
                                               JOIN nucleo_financiero.cuenta_billetera c ON c.id = b.cuenta_billetera_id
                                              WHERE b.transaccion_id = t.id AND c.usuario_id IS NOT NULL) u ON true
                         WHERE t.tipo = ? AND t.estado IN ('APLICADA', 'REVERSADA')
                           AND (a.fecha AT TIME ZONE 'America/La_Paz')::date BETWEEN ? AND ?
                           AND NOT EXISTS (SELECT 1 FROM nucleo_financiero.asiento_contable r
                                            WHERE r.asiento_reversa_id = a.id
                                              AND (r.fecha AT TIME ZONE 'America/La_Paz')::date <= ?)
                        """,
                        moneda.name(),
                        tipo,
                        periodo.inicio(),
                        periodo.fin(),
                        periodo.fin()));
    }

    /** Lo mismo para los asientos que tocaron las cuentas 4.1. Sin transaccion de billetera no se sabe de quien es. */
    public PersonasDetras personasPorComision(DSLContext dsl, Periodo periodo, Moneda moneda) {
        return PersonasDetras.deImportes(
                dsl,
                DSL.resultQuery(
                        """
                        SELECT u.usuario_id, i.monto
                          FROM nucleo_financiero.asiento_contable a
                          JOIN LATERAL (SELECT SUM(m.haber - m.debe) AS monto FROM nucleo_financiero.movimiento_contable m
                                          JOIN nucleo_financiero.cuenta_contable c ON c.id = m.cuenta_id
                                         WHERE m.asiento_id = a.id AND m.moneda = ?
                                           AND (c.codigo = '4.1' OR c.codigo LIKE '4.1.%')) i ON i.monto > 0
                          LEFT JOIN LATERAL (SELECT DISTINCT cb.usuario_id FROM nucleo_financiero.transaccion_billetera t
                                               JOIN nucleo_financiero.movimiento_billetera b ON b.transaccion_id = t.id
                                               JOIN nucleo_financiero.cuenta_billetera cb ON cb.id = b.cuenta_billetera_id
                                              WHERE (t.id = a.origen_id OR t.asiento_contable_id = a.id)
                                                AND cb.usuario_id IS NOT NULL) u ON true
                         WHERE a.estado = 'CONFIRMADO'
                           AND (a.fecha AT TIME ZONE 'America/La_Paz')::date BETWEEN ? AND ?
                           AND NOT EXISTS (SELECT 1 FROM nucleo_financiero.asiento_contable r
                                            WHERE r.asiento_reversa_id = a.id
                                              AND (r.fecha AT TIME ZONE 'America/La_Paz')::date <= ?)
                        """,
                        moneda.name(), periodo.inicio(), periodo.fin(), periodo.fin()));
    }

    /**
     * El HABER neto de una cuenta del plan y sus hijas en el periodo: 4.1 son los ingresos por comisiones y 4.2 los de
     * publicidad. Suma tambien los contra-asientos, que nacen REVERSADO (R-AUD-11): sin ellos un ingreso devuelto entero
     * seguia contando. Los casos son origenes, no asientos: contar los contra-asientos pasaria el minimo que protege.
     */
    public Total ingresosDeCuenta(DSLContext dsl, String cuenta, Periodo periodo, Moneda moneda) {
        org.jooq.Record r = dsl.fetchSingle(
                """
                        SELECT COALESCE(SUM(m.haber - m.debe), 0), count(DISTINCT a.origen_id)
                          FROM nucleo_financiero.movimiento_contable m
                          JOIN nucleo_financiero.cuenta_contable c ON c.id = m.cuenta_id
                          JOIN nucleo_financiero.asiento_contable a ON a.id = m.asiento_id AND a.estado IN ('CONFIRMADO', 'REVERSADO')
                         WHERE (c.codigo = ? OR c.codigo LIKE ? || '.%') AND m.moneda = ?
                           AND (a.fecha AT TIME ZONE 'America/La_Paz')::date BETWEEN ? AND ?
                        """,
                cuenta, cuenta, moneda.name(), periodo.inicio(), periodo.fin());
        return new Total(Dinero.de(r.get(0, BigDecimal.class), moneda), r.get(1, Long.class));
    }

    /** Ingresos por comisiones: las cuentas 4.1 del plan. */
    public Total ingresosPorComision(DSLContext dsl, Periodo periodo, Moneda moneda) {
        return ingresosDeCuenta(dsl, "4.1", periodo, moneda);
    }
}
