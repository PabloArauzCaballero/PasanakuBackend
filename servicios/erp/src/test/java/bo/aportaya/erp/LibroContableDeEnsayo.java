package bo.aportaya.erp;

import bo.aportaya.erp.dominio.LibroContable;
import java.math.BigDecimal;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;

/**
 * DOBLE de prueba de {@link LibroContable} (regla 65): responde lo que {@code nucleo-financiero} responderia por su
 * contrato ({@code consultarSaldosDelPeriodo}, {@code consultarCuentasContables}) leyendo las tablas de la base de
 * PRUEBA donde las fixturas escriben los asientos. Solo existe en {@code src/test}: el codigo de produccion de erp no
 * lee el esquema ajeno (H4.S5.M1). Replica las sumas del productor (por moneda; saldo con el signo de la naturaleza);
 * lo que el productor real hace esta probado en {@code LibroDelPeriodoRepositorioTest} de nucleo-financiero.
 */
final class LibroContableDeEnsayo implements LibroContable {

    private final DSLContext dsl;

    LibroContableDeEnsayo(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Override
    public Optional<SaldosDelPeriodo> saldosDelPeriodo(UUID periodoId) {
        var totales = dsl.fetch(
                        """
                        SELECT m.moneda, sum(m.debe) AS debe, sum(m.haber) AS haber
                          FROM nucleo_financiero.movimiento_contable m
                          JOIN nucleo_financiero.asiento_contable a ON a.id = m.asiento_id
                         WHERE a.periodo_contable_id = ?
                         GROUP BY m.moneda ORDER BY m.moneda
                        """,
                        periodoId)
                .map(f -> new Total(
                        f.get("moneda", String.class).strip(),
                        f.get("debe", BigDecimal.class),
                        f.get("haber", BigDecimal.class)));
        var saldos = dsl.fetch(
                        """
                        SELECT c.codigo, c.tipo, m.moneda,
                               sum(CASE WHEN c.naturaleza = 'DEUDORA' THEN m.debe - m.haber
                                        ELSE m.haber - m.debe END) AS saldo
                          FROM nucleo_financiero.movimiento_contable m
                          JOIN nucleo_financiero.asiento_contable a ON a.id = m.asiento_id
                          JOIN nucleo_financiero.cuenta_contable c ON c.id = m.cuenta_id
                         WHERE a.periodo_contable_id = ?
                         GROUP BY c.codigo, c.tipo, c.naturaleza, m.moneda ORDER BY c.codigo, m.moneda
                        """,
                        periodoId)
                .map(f -> new SaldoDeCuenta(
                        f.get("codigo", String.class),
                        f.get("tipo", String.class),
                        f.get("moneda", String.class).strip(),
                        f.get("saldo", BigDecimal.class)));
        return Optional.of(new SaldosDelPeriodo(totales, saldos));
    }

    @Override
    public Optional<List<CuentaDeGasto>> cuentasDeGasto(String moneda) {
        return Optional.of(dsl.fetch(
                        """
                        SELECT id, codigo, nombre FROM nucleo_financiero.cuenta_contable
                         WHERE tipo = 'EGRESO' AND es_cuenta_de_movimiento AND moneda = ? ORDER BY codigo
                        """,
                        moneda)
                .map(f -> new CuentaDeGasto(
                        f.get("id", UUID.class), f.get("codigo", String.class), f.get("nombre", String.class))));
    }

    @Override
    public Optional<Map<UUID, Boolean>> cuentasDeMovimiento(Collection<UUID> cuentaIds) {
        Map<UUID, Boolean> marcas = new LinkedHashMap<>();
        for (UUID id : cuentaIds) {
            var fila = dsl.fetchOne(
                    "SELECT es_cuenta_de_movimiento FROM nucleo_financiero.cuenta_contable WHERE id = ?", id);
            if (fila != null) {
                marcas.put(id, fila.get(0, Boolean.class));
            }
        }
        return Optional.of(marcas);
    }
}
