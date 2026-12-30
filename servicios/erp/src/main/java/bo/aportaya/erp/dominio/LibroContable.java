package bo.aportaya.erp.dominio;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Lo que {@code erp} necesita del libro contable y no es suyo: los agregados de un periodo (debe y haber por moneda,
 * saldo por cuenta) y si una cuenta es de movimiento. El dueno es {@code nucleo-financiero} (invariante 12); se le
 * pregunta por su contrato, nunca leyendo su base (regla 98.1.1, H4.S5.M1).
 *
 * <p>{@link Optional#empty()} es «no se pudo saber» y NUNCA se lee como «el periodo no tiene asientos»: quien cierra o
 * genera un estado con eso, se niega (falla cerrado).
 */
public interface LibroContable {

    Optional<SaldosDelPeriodo> saldosDelPeriodo(UUID periodoId);

    /** Por cada cuenta pedida que existe, si es de movimiento. Las que no existen no aparecen. */
    Optional<Map<UUID, Boolean>> cuentasDeMovimiento(Collection<UUID> cuentaIds);

    /** Las cuentas de gasto a las que se puede asentar una factura, por codigo. Vacio: no se pudo saber. */
    Optional<List<CuentaDeGasto>> cuentasDeGasto(String moneda);

    /** El banco de la empresa segun el mayor entre dos dias, inclusive. Vacio: no se pudo saber. */
    default Optional<BancoPropio> bancoPropio(String moneda, java.time.LocalDate desde, java.time.LocalDate hasta) {
        return Optional.empty();
    }

    record BancoPropio(
            BigDecimal saldoInicial,
            BigDecimal saldoFinal,
            List<MovimientoDelBanco> movimientos,
            boolean truncado,
            List<FlujoDeCaja.Realizado> meses) {}

    record MovimientoDelBanco(UUID asientoId, java.time.LocalDate fecha, BigDecimal debe, BigDecimal haber) {}

    record CuentaDeGasto(UUID id, String codigo, String nombre) {}

    record SaldosDelPeriodo(List<Total> totales, List<SaldoDeCuenta> saldos) {

        public SaldosDelPeriodo {
            totales = List.copyOf(totales);
            saldos = List.copyOf(saldos);
        }

        /** Las monedas presentes: un estado o un cierre de varias no se suma en una cifra (regla 91.1.2). */
        public long monedas() {
            return java.util.stream.Stream.concat(
                            totales.stream().map(Total::moneda), saldos.stream().map(SaldoDeCuenta::moneda))
                    .distinct()
                    .count();
        }
    }

    record Total(String moneda, BigDecimal debe, BigDecimal haber) {}

    record SaldoDeCuenta(String codigo, String tipo, String moneda, BigDecimal saldo) {}
}
