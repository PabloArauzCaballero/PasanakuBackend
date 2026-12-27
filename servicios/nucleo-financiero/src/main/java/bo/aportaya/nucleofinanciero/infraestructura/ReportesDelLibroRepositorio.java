package bo.aportaya.nucleofinanciero.infraestructura;

import bo.aportaya.nucleofinanciero.dominio.CsvDeReportes.Cuenta;
import bo.aportaya.nucleofinanciero.dominio.CsvDeReportes.Sumas;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Repository;

/**
 * CU-193 · mayor y sumas y saldos, sumados desde las lineas del mayor (regla 91.1.5). El saldo va con el signo de la
 * naturaleza de la cuenta: en una deudora suma el debe, en una acreedora el haber.
 */
@Repository
public class ReportesDelLibroRepositorio {

    public Optional<Cuenta> cuenta(DSLContext dsl, String codigo) {
        return dsl.fetchOptional(
                        "SELECT codigo, nombre, moneda, naturaleza FROM nucleo_financiero.cuenta_contable WHERE codigo = ?",
                        codigo)
                .map(r -> new Cuenta(
                        r.get("codigo", String.class),
                        r.get("nombre", String.class),
                        r.get("moneda", String.class),
                        "DEUDORA".equals(r.get("naturaleza", String.class))));
    }

    /**
     * El dia contable: el del hecho, salvo que su periodo empiece despues (llego con el mes cerrado); ahi cuenta desde el
     * primer dia del periodo, asi el reporte de un mes cerrado no cambia (R-CTB-01).
     */
    private static final String DIA = "GREATEST((a.fecha AT TIME ZONE 'America/La_Paz')::date, p.inicio)";

    private static final String CON_PERIODO =
            """
             JOIN nucleo_financiero.asiento_contable a ON a.id = m.asiento_id
             LEFT JOIN aportes.fn_ctb_inicios_de_periodo() p
                    ON p.periodo_id = COALESCE(a.periodo_contable_id, aportes.fn_ctb_periodo_de(a.fecha))
            """;

    /** Las cuentas con saldo al empezar o movimiento entre los dias contables {@code desde} y {@code hasta}. */
    public List<Sumas> sumas(DSLContext dsl, LocalDate desde, LocalDate hasta) {
        return dsl.fetch(
                        """
                        SELECT c.codigo, c.nombre, c.moneda, c.naturaleza,
                               COALESCE(SUM(m.debe - m.haber) FILTER (WHERE %1$s < CAST(? AS date)), 0) AS previo,
                               COALESCE(SUM(m.debe) FILTER (WHERE %1$s >= CAST(? AS date)), 0) AS debe,
                               COALESCE(SUM(m.haber) FILTER (WHERE %1$s >= CAST(? AS date)), 0) AS haber
                          FROM nucleo_financiero.cuenta_contable c
                          JOIN nucleo_financiero.movimiento_contable m ON m.cuenta_id = c.id
                        %2$s
                         WHERE %1$s <= CAST(? AS date)
                         GROUP BY c.codigo, c.nombre, c.moneda, c.naturaleza
                         ORDER BY c.codigo, c.moneda
                        """
                                .formatted(DIA, CON_PERIODO),
                        desde,
                        desde,
                        desde,
                        hasta)
                .map(r -> {
                    boolean deudora = "DEUDORA".equals(r.get("naturaleza", String.class));
                    BigDecimal previo = r.get("previo", BigDecimal.class);
                    return new Sumas(
                            new Cuenta(
                                    r.get("codigo", String.class),
                                    r.get("nombre", String.class),
                                    r.get("moneda", String.class),
                                    deudora),
                            deudora ? previo : previo.negate(),
                            r.get("debe", BigDecimal.class),
                            r.get("haber", BigDecimal.class));
                });
    }

    public BigDecimal saldoAl(DSLContext dsl, Cuenta cuenta, LocalDate antesDe) {
        BigDecimal neto = dsl.fetchSingle(
                        """
                        SELECT COALESCE(SUM(m.debe - m.haber), 0) FROM nucleo_financiero.movimiento_contable m
                          JOIN nucleo_financiero.cuenta_contable c ON c.id = m.cuenta_id
                        %s
                         WHERE c.codigo = ? AND %s < CAST(? AS date)
                        """
                                .formatted(CON_PERIODO, DIA),
                        cuenta.codigo(),
                        antesDe)
                .get(0, BigDecimal.class);
        return cuenta.deudora() ? neto : neto.negate();
    }

    /** Los asientos de la cuenta con su dia contable, del mas viejo al mas nuevo. */
    public Map<UUID, LocalDate> delMayor(DSLContext dsl, String cuenta, LocalDate desde, LocalDate hasta, int limite) {
        var dias = new LinkedHashMap<UUID, LocalDate>();
        dsl.fetch(
                        """
                        SELECT a.id, %1$s AS dia
                          FROM nucleo_financiero.movimiento_contable m
                          JOIN nucleo_financiero.cuenta_contable c ON c.id = m.cuenta_id
                        %2$s
                         WHERE c.codigo = ? AND %1$s BETWEEN CAST(? AS date) AND CAST(? AS date)
                         GROUP BY a.id, a.numero, dia
                         ORDER BY dia, a.numero
                         LIMIT ?
                        """
                                .formatted(DIA, CON_PERIODO),
                        cuenta,
                        desde,
                        hasta,
                        limite)
                .forEach(r -> dias.put(r.get("id", UUID.class), r.get("dia", LocalDate.class)));
        return dias;
    }
}
