package bo.aportaya.nucleofinanciero.infraestructura;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/** El banco de la empresa (cuentas 1.1.04, R-CTB-24) segun el mayor. Nunca toca las cuentas de la gente. */
@Component
public class BancoPropioRepositorio {

    private static final String DE_LA_CUENTA =
            """
              FROM nucleo_financiero.movimiento_contable m
              JOIN nucleo_financiero.asiento_contable a ON a.id = m.asiento_id
              JOIN nucleo_financiero.cuenta_contable c ON c.id = m.cuenta_id
             WHERE (c.codigo = '1.1.04' OR c.codigo LIKE '1.1.04.%') AND a.estado <> 'BORRADOR' AND m.moneda = ?
            """;

    /** Saldo (debe menos haber: es un activo) de lo anterior a ese dia de Bolivia. */
    public BigDecimal saldoAntesDe(DSLContext dsl, String moneda, LocalDate dia) {
        return dsl.fetchOne(
                        "SELECT COALESCE(SUM(m.debe - m.haber), 0) " + DE_LA_CUENTA
                                + " AND (a.fecha AT TIME ZONE 'America/La_Paz')::date < ?::date",
                        moneda,
                        dia)
                .get(0, BigDecimal.class);
    }

    public List<Movimiento> movimientos(
            DSLContext dsl, String moneda, LocalDate desde, LocalDate hasta, int limite) {
        return dsl.fetch(
                        "SELECT m.asiento_id, (a.fecha AT TIME ZONE 'America/La_Paz')::date AS dia, m.debe, m.haber "
                                + DE_LA_CUENTA
                                + " AND (a.fecha AT TIME ZONE 'America/La_Paz')::date BETWEEN ?::date AND ?::date"
                                + " ORDER BY a.fecha, m.id LIMIT ?",
                        moneda,
                        desde,
                        hasta,
                        limite)
                .map(f -> new Movimiento(
                        f.get("asiento_id", UUID.class),
                        f.get("dia", LocalDate.class),
                        f.get("debe", BigDecimal.class),
                        f.get("haber", BigDecimal.class)));
    }

    public record Movimiento(UUID asientoId, LocalDate fecha, BigDecimal debe, BigDecimal haber) {}
}
