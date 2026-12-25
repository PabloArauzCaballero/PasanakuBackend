package bo.aportaya.nucleofinanciero.infraestructura;

import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Periodo;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Repository;

/**
 * Tableros · los saldos del MAYOR al cierre de un dia, y lo que espera en tesoreria. Un saldo suma tambien los contra-asientos:
 * se escriben {@code REVERSADO} y el original sigue {@code CONFIRMADO} (CU-24), asi que mirar solo los confirmados contaria
 * dos veces lo devuelto. Como el contra-asiento lleva su propia fecha, el saldo de un dia pasado no cambia.
 */
@Repository
public class SaldosDelMayorRepositorio {

    /** Cuentas por cobrar por subrogacion: garantia la anota siempre contra {@link #FONDO_DE_GARANTIA}. */
    public static final String DEUDA_AL_FONDO = "1.2.02";

    private static final String FONDO_DE_GARANTIA = "2.1.03";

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
     * Lo que se debe en esas cuentas, cada una por separado y nunca menos de cero: un fondo de garantia en negativo no paga lo que se
     * les debe a las personas, y restarlo taparia un faltante.
     */
    public Saldo debido(DSLContext dsl, LocalDate dia, Moneda moneda, String... cuentas) {
        Dinero total = Dinero.cero(moneda);
        for (String cuenta : cuentas) {
            Dinero saldo = enPlata(dsl, dia, moneda, cuenta).monto();
            total = saldo.monto().signum() > 0 ? total.mas(saldo) : total;
        }
        return new Saldo(total, al(dsl, dia, moneda, cuentas).asientos());
    }

    /**
     * Lo que esa cuenta tiene en plata. El fondo de garantia incluye lo que los morosos le deben, que todavia no entro: se le resta a el
     * y a nadie mas, porque es plata que le falta al fondo y no a las personas.
     */
    private Saldo enPlata(DSLContext dsl, LocalDate dia, Moneda moneda, String cuenta) {
        Saldo s = al(dsl, dia, moneda, cuenta);
        return FONDO_DE_GARANTIA.equals(cuenta)
                ? new Saldo(s.monto().menos(al(dsl, dia, moneda, DEUDA_AL_FONDO).monto()), s.asientos())
                : s;
    }

    /** Por cuanto quedo en negativo esa cuenta; cero si no lo esta. */
    public Saldo negativo(DSLContext dsl, LocalDate dia, Moneda moneda, String cuenta) {
        Saldo s = enPlata(dsl, dia, moneda, cuenta);
        return s.monto().monto().signum() < 0 ? s : new Saldo(Dinero.cero(moneda), s.asientos());
    }

    /**
     * Lo que salio de la custodia hacia los beneficiarios en los asientos de entrega: el neto, sin ninguna deduccion. Un
     * contra-asiento resta el dia en que ocurre.
     */
    public Saldo entregado(DSLContext dsl, Periodo periodo, Moneda moneda, String custodia) {
        Record r = dsl.fetchSingle(
                """
                SELECT COALESCE(SUM(m.haber - m.debe), 0), count(DISTINCT a.id)
                  FROM nucleo_financiero.asiento_contable a
                  LEFT JOIN nucleo_financiero.asiento_contable o ON o.id = a.asiento_reversa_id
                  JOIN nucleo_financiero.movimiento_contable m ON m.asiento_id = a.id AND m.moneda = ?
                  JOIN nucleo_financiero.cuenta_contable c ON c.id = m.cuenta_id AND c.codigo = ?
                 WHERE COALESCE(o.origen_tipo, a.origen_tipo) = 'ENTREGA' AND a.estado IN ('CONFIRMADO', 'REVERSADO')
                   AND (a.fecha AT TIME ZONE 'America/La_Paz')::date BETWEEN ? AND ?
                """,
                moneda.name(),
                custodia,
                periodo.inicio(),
                periodo.fin());
        return new Saldo(Dinero.de(r.get(0, BigDecimal.class), moneda), r.get(1, Long.class));
    }

    /** Lo que entro a cuentas de ingreso en el periodo. Un contra-asiento resta el dia en que ocurre. */
    public Saldo ingresos(DSLContext dsl, Periodo periodo, Moneda moneda) {
        Saldo s = movido(dsl, periodo, moneda, "INGRESO");
        return new Saldo(Dinero.cero(moneda).menos(s.monto()), s.asientos());
    }

    /** Lo que se cargo a cuentas de egreso en el periodo. */
    public Saldo gastos(DSLContext dsl, Periodo periodo, Moneda moneda) {
        return movido(dsl, periodo, moneda, "EGRESO");
    }

    /** Debe menos haber de todas las cuentas de ese tipo: por el tipo y no por el codigo, asi una cuenta nueva entra sola. */
    private static Saldo movido(DSLContext dsl, Periodo periodo, Moneda moneda, String tipo) {
        Record r = dsl.fetchSingle(
                """
                SELECT COALESCE(SUM(m.debe - m.haber), 0), count(DISTINCT a.id)
                  FROM nucleo_financiero.movimiento_contable m
                  JOIN nucleo_financiero.cuenta_contable c ON c.id = m.cuenta_id AND c.tipo = ?
                  JOIN nucleo_financiero.asiento_contable a ON a.id = m.asiento_id AND a.estado <> 'BORRADOR'
                 WHERE m.moneda = ? AND (a.fecha AT TIME ZONE 'America/La_Paz')::date BETWEEN ? AND ?
                """,
                tipo,
                moneda.name(),
                periodo.inicio(),
                periodo.fin());
        return new Saldo(Dinero.de(r.get(0, BigDecimal.class), moneda), r.get(1, Long.class));
    }

    /**
     * Cuantos dias hace que entro lo mas viejo que sigue en esa cuenta, dando por salido primero lo que entro primero. Vacio si no
     * queda nada. En mas de una moneda, la mas atrasada.
     */
    public Optional<Integer> diasDeLoMasViejo(DSLContext dsl, LocalDate dia, String cuenta) {
        return Optional.ofNullable(dsl.fetchSingle(
                        """
                        WITH lineas AS (
                          SELECT m.moneda, m.debe, (a.fecha AT TIME ZONE 'America/La_Paz')::date AS dia,
                                 SUM(m.debe) OVER (PARTITION BY m.moneda ORDER BY a.fecha, m.id) AS entrado,
                                 SUM(m.haber) OVER (PARTITION BY m.moneda) AS salido
                            FROM nucleo_financiero.movimiento_contable m
                            JOIN nucleo_financiero.cuenta_contable c ON c.id = m.cuenta_id AND c.codigo = ?
                            JOIN nucleo_financiero.asiento_contable a ON a.id = m.asiento_id AND a.estado <> 'BORRADOR'
                           WHERE (a.fecha AT TIME ZONE 'America/La_Paz')::date <= ?
                        )
                        SELECT ?::date - min(dia) FROM lineas WHERE debe > 0 AND entrado > salido
                        """,
                        cuenta,
                        dia,
                        dia)
                .get(0, Integer.class));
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
