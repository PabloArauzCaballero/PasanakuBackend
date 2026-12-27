package bo.aportaya.nucleofinanciero.infraestructura;

import bo.aportaya.nucleofinanciero.dominio.CsvDeReportes.Cuenta;
import bo.aportaya.nucleofinanciero.dominio.CsvDeReportes.Sumas;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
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

    /** Las cuentas con saldo al empezar o movimiento en el periodo [desde, antesDe). */
    public List<Sumas> sumas(DSLContext dsl, OffsetDateTime desde, OffsetDateTime antesDe) {
        return dsl.fetch(
                        """
                        SELECT c.codigo, c.nombre, c.moneda, c.naturaleza,
                               COALESCE(SUM(m.debe - m.haber) FILTER (WHERE a.fecha < CAST(? AS timestamptz)), 0) AS previo,
                               COALESCE(SUM(m.debe) FILTER (WHERE a.fecha >= CAST(? AS timestamptz)), 0) AS debe,
                               COALESCE(SUM(m.haber) FILTER (WHERE a.fecha >= CAST(? AS timestamptz)), 0) AS haber
                          FROM nucleo_financiero.cuenta_contable c
                          JOIN nucleo_financiero.movimiento_contable m ON m.cuenta_id = c.id
                          JOIN nucleo_financiero.asiento_contable a ON a.id = m.asiento_id
                         WHERE a.fecha < CAST(? AS timestamptz)
                         GROUP BY c.codigo, c.nombre, c.moneda, c.naturaleza
                         ORDER BY c.codigo, c.moneda
                        """,
                        desde,
                        desde,
                        desde,
                        antesDe)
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

    public BigDecimal saldoAl(DSLContext dsl, Cuenta cuenta, OffsetDateTime antesDe) {
        BigDecimal neto = dsl.fetchSingle(
                        """
                        SELECT COALESCE(SUM(m.debe - m.haber), 0) FROM nucleo_financiero.movimiento_contable m
                          JOIN nucleo_financiero.cuenta_contable c ON c.id = m.cuenta_id
                          JOIN nucleo_financiero.asiento_contable a ON a.id = m.asiento_id
                         WHERE c.codigo = ? AND a.fecha < CAST(? AS timestamptz)
                        """,
                        cuenta.codigo(),
                        antesDe)
                .get(0, BigDecimal.class);
        return cuenta.deudora() ? neto : neto.negate();
    }
}
