package bo.aportaya.erp.dominio;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * El flujo de caja de la empresa en una moneda: lo que ya paso por el banco (del mayor) y lo que falta cobrar y pagar segun
 * sus vencimientos. Lo vencido se proyecta en el mes en curso y se dice aparte: no se supone cuando entra.
 */
public final class FlujoDeCaja {

    public record Pendiente(LocalDate vencimiento, boolean esCobro, BigDecimal saldo) {}

    public record Realizado(YearMonth mes, BigDecimal ingresos, BigDecimal egresos) {}

    public record Previsto(YearMonth mes, BigDecimal porCobrar, BigDecimal porPagar, BigDecimal saldoProyectado) {}

    public record Vencido(BigDecimal porCobrar, BigDecimal porPagar) {}

    public record Flujo(List<Realizado> realizado, Vencido vencido, List<Previsto> previsto) {}

    public static Flujo armar(
            BigDecimal saldoHoy, List<Realizado> realizado, List<Pendiente> pendientes, LocalDate hoy, int meses) {
        var actual = YearMonth.from(hoy);
        var vencido = ceros();
        Map<YearMonth, BigDecimal[]> futuro = new TreeMap<>();
        for (int i = 0; i < meses; i++) {
            futuro.put(actual.plusMonths(i), ceros());
        }
        for (var p : pendientes) {
            int lado = p.esCobro() ? 0 : 1;
            boolean atrasado = p.vencimiento().isBefore(hoy);
            if (atrasado) {
                vencido[lado] = vencido[lado].add(p.saldo());
            }
            var suma = futuro.get(atrasado ? actual : YearMonth.from(p.vencimiento()));
            if (suma != null) {
                suma[lado] = suma[lado].add(p.saldo());
            }
        }
        var saldo = saldoHoy;
        List<Previsto> previsto = new ArrayList<>();
        for (var e : futuro.entrySet()) {
            saldo = saldo.add(e.getValue()[0]).subtract(e.getValue()[1]);
            previsto.add(new Previsto(e.getKey(), e.getValue()[0], e.getValue()[1], saldo));
        }
        return new Flujo(realizado, new Vencido(vencido[0], vencido[1]), previsto);
    }

    private static BigDecimal[] ceros() {
        return new BigDecimal[] {BigDecimal.ZERO.setScale(2), BigDecimal.ZERO.setScale(2)};
    }

    private FlujoDeCaja() {}
}
