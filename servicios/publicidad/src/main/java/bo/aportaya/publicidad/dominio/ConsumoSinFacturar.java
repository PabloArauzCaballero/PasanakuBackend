package bo.aportaya.publicidad.dominio;

import bo.aportaya.publicidad.dominio.LineasDeFactura.ConsumoDeCampana;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * CU-114 · que consumo de una cuenta no se facturo todavia, mes por mes. Puro.
 *
 * <p>Una factura emitida no se toca. Lo que entro despues de emitirla es la diferencia entre lo consumido en ese mes y lo que
 * las facturas ya cobraron de el, y va en la factura siguiente con una linea que dice de que mes es. La misma cuenta la usan
 * la factura, la consulta de pendientes y el control diario: no hay dos formas de contestar cuanto falta.
 */
public final class ConsumoSinFacturar {

    private static final int CENTAVOS = 2;

    private final Map<YearMonth, List<ConsumoDeCampana>> consumos;
    private final Map<YearMonth, List<Facturado>> facturados;
    private final Set<YearMonth> liquidados;

    public ConsumoSinFacturar(List<ConsumoDeCampana> consumos, List<Facturado> facturados) {
        this.consumos = consumos.stream()
                .filter(c -> c.consumo().signum() > 0)
                .collect(Collectors.groupingBy(ConsumoDeCampana::mes, TreeMap::new, Collectors.toList()));
        this.facturados = facturados.stream().collect(Collectors.groupingBy(Facturado::mes));
        this.liquidados = facturados.stream().map(Facturado::factura).collect(Collectors.toSet());
    }

    /**
     * Un importe ya cobrado: el mes de la factura que lo cobro, el mes en que se consumio y la campana. Las facturas de antes
     * no tienen lineas: vienen con su total y sin campana.
     */
    public record Facturado(YearMonth factura, YearMonth mes, UUID campanaId, BigDecimal monto) {}

    /** Un mes de la cuenta: {@code pendiente} es lo que falta facturar; negativo, lo que se facturo de mas. */
    public record Mes(
            YearMonth mes, BigDecimal consumo, BigDecimal facturado, BigDecimal pendiente, boolean liquidado) {}

    /** Lo que cobra la factura de {@code mes}: lo suyo y lo que quedo afuera de los meses anteriores ya liquidados. */
    public List<ConsumoDeCampana> paraLaFacturaDe(YearMonth mes) {
        List<ConsumoDeCampana> lineas = new ArrayList<>();
        if (liquidados.contains(mes)) {
            return lineas;
        }
        consumos.keySet().stream()
                .filter(m -> m.equals(mes) || (m.isBefore(mes) && liquidados.contains(m)))
                .forEach(m -> lineas.addAll(faltante(m)));
        return lineas;
    }

    /** Los meses que no cierran, del mas viejo al mas nuevo: les falta facturar o se facturo de mas. */
    public List<Mes> queNoCierranHasta(YearMonth ultimo) {
        return Stream.concat(consumos.keySet().stream(), facturados.keySet().stream())
                .distinct()
                .filter(m -> !m.isAfter(ultimo))
                .sorted()
                .map(m -> new Mes(m, consumido(m), cobrado(m), pendiente(m), liquidados.contains(m)))
                .filter(m ->
                        m.pendiente().setScale(CENTAVOS, RoundingMode.HALF_UP).signum() != 0)
                .toList();
    }

    public boolean liquidado(YearMonth mes) {
        return liquidados.contains(mes);
    }

    public BigDecimal consumido(YearMonth mes) {
        return consumos.getOrDefault(mes, List.of()).stream()
                .map(ConsumoDeCampana::consumo)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private BigDecimal cobrado(YearMonth mes) {
        return facturados.getOrDefault(mes, List.of()).stream()
                .map(Facturado::monto)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** Un total sin lineas ya venia redondeado al centavo: esa diferencia no es consumo pendiente. */
    private BigDecimal pendiente(YearMonth mes) {
        BigDecimal falta = consumido(mes).subtract(cobrado(mes));
        boolean sinLineas = facturados.getOrDefault(mes, List.of()).stream().anyMatch(f -> f.campanaId() == null);
        boolean soloRedondeo = consumido(mes)
                        .setScale(CENTAVOS, RoundingMode.HALF_UP)
                        .compareTo(cobrado(mes).setScale(CENTAVOS, RoundingMode.HALF_UP))
                == 0;
        return sinLineas && soloRedondeo ? BigDecimal.ZERO : falta;
    }

    private List<ConsumoDeCampana> faltante(YearMonth mes) {
        List<ConsumoDeCampana> delMes = consumos.get(mes);
        Map<UUID, BigDecimal> cobrado = new HashMap<>();
        for (Facturado f : facturados.getOrDefault(mes, List.of())) {
            if (f.campanaId() != null) {
                cobrado.merge(f.campanaId(), f.monto(), BigDecimal::add);
            } else {
                LineasDeFactura.repartir(f.monto(), delMes)
                        .forEach(l -> cobrado.merge(l.campanaId(), l.monto(), BigDecimal::add));
            }
        }
        // El tope es lo que le falta al mes entero: el reparto de un total viejo no puede cobrar un centavo de mas.
        BigDecimal resta = pendiente(mes);
        List<ConsumoDeCampana> lineas = new ArrayList<>();
        for (ConsumoDeCampana c : delMes) {
            BigDecimal falta = c.consumo()
                    .subtract(cobrado.getOrDefault(c.campanaId(), BigDecimal.ZERO))
                    .min(resta);
            if (falta.signum() > 0) {
                lineas.add(new ConsumoDeCampana(c.campanaId(), mes, falta));
                resta = resta.subtract(falta);
            }
        }
        return lineas;
    }
}
