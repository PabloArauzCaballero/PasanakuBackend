package bo.aportaya.publicidad.dominio;

import bo.aportaya.publicidad.dominio.LineasDeFactura.ConsumoDeCampana;
import bo.aportaya.publicidad.dominio.LineasDeFactura.Linea;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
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
 *
 * <p>El importe sale del acumulado ({@link LineasDeFactura#porAcumulado}): la suma de las facturas es lo gastado redondeado
 * una sola vez, aunque una campana cruce varios meses.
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
     * Algo ya cobrado: el mes de la factura que lo cobro, el mes en que se consumio, la campana, el consumo y el importe.
     * Las facturas de antes no tienen lineas: vienen con su total en los dos y sin campana.
     */
    public record Facturado(YearMonth factura, YearMonth mes, UUID campanaId, BigDecimal consumo, BigDecimal monto) {}

    /** Un mes de la cuenta: {@code pendiente} es lo que falta facturar; negativo, lo que se facturo de mas. */
    public record Mes(
            YearMonth mes, BigDecimal consumo, BigDecimal facturado, BigDecimal pendiente, boolean liquidado) {}

    /**
     * Las lineas de la factura de {@code mes}: lo suyo, lo que quedo afuera de los meses anteriores ya liquidados y las
     * fracciones de centavo de los que por si solos no llegaban a facturarse. Vacia si no hay nada que cobrar.
     */
    public List<Linea> paraLaFacturaDe(YearMonth mes) {
        if (liquidados.contains(mes)) {
            return List.of();
        }
        Set<YearMonth> sinLlegar = new HashSet<>();
        for (YearMonth anterior : consumos.keySet()) {
            if (anterior.isBefore(mes)
                    && !liquidados.contains(anterior)
                    && lineasDe(anterior, sinLlegar).isEmpty()) {
                sinLlegar.add(anterior);
            }
        }
        return lineasDe(mes, sinLlegar);
    }

    private List<Linea> lineasDe(YearMonth mes, Set<YearMonth> sinLlegar) {
        List<ConsumoDeCampana> aCobrar = new ArrayList<>();
        consumos.keySet().stream()
                .filter(m -> m.equals(mes) || (m.isBefore(mes) && (liquidados.contains(m) || sinLlegar.contains(m))))
                .forEach(m -> aCobrar.addAll(faltante(m)));
        Map<UUID, LineasDeFactura.Cobrado> antes = new HashMap<>();
        facturados.forEach((m, cobros) -> cobros.stream()
                .flatMap(f -> porCampana(m, f))
                .forEach(l -> antes.merge(
                        l.campanaId(),
                        new LineasDeFactura.Cobrado(l.consumo(), l.monto()),
                        LineasDeFactura.Cobrado::mas)));
        return LineasDeFactura.porAcumulado(aCobrar, antes);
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

    /** Cierto si algun mes se facturo por mas de lo consumido: hasta corregirlo, cobrar otro cobraria dos veces lo mismo. */
    public boolean facturadaDeMas() {
        return facturados.keySet().stream()
                .anyMatch(m ->
                        pendiente(m).setScale(CENTAVOS, RoundingMode.HALF_UP).signum() < 0);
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
                .map(Facturado::consumo)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** Un total sin lineas ya venia redondeado al centavo: esa diferencia no es consumo pendiente. */
    private BigDecimal pendiente(YearMonth mes) {
        return cerroConRedondeo(mes) ? BigDecimal.ZERO : consumido(mes).subtract(cobrado(mes));
    }

    private boolean cerroConRedondeo(YearMonth mes) {
        return facturados.getOrDefault(mes, List.of()).stream().anyMatch(f -> f.campanaId() == null)
                && consumido(mes)
                                .setScale(CENTAVOS, RoundingMode.HALF_UP)
                                .compareTo(cobrado(mes).setScale(CENTAVOS, RoundingMode.HALF_UP))
                        == 0;
    }

    /**
     * Un cobro, por campana. Un total de antes se reparte entre lo del mes que ninguna linea cobro: lo que llego tarde y ya se
     * facturo tiene la suya, y contarlo tambien aca lo cobraria otra vez. Si el total cierra con eso, lo cubrio entero.
     */
    private Stream<Linea> porCampana(YearMonth mes, Facturado f) {
        if (f.campanaId() != null) {
            return Stream.of(new Linea(f.campanaId(), mes, f.consumo(), f.monto()));
        }
        Map<UUID, BigDecimal> conLinea = facturados.get(mes).stream()
                .filter(l -> l.campanaId() != null)
                .collect(Collectors.toMap(Facturado::campanaId, Facturado::consumo, BigDecimal::add));
        List<ConsumoDeCampana> resto = consumos.getOrDefault(mes, List.of()).stream()
                .map(c -> new ConsumoDeCampana(
                        c.campanaId(),
                        mes,
                        c.consumo().subtract(conLinea.getOrDefault(c.campanaId(), BigDecimal.ZERO))))
                .filter(c -> c.consumo().signum() > 0)
                .toList();
        if (resto.isEmpty()) {
            return Stream.empty();
        }
        boolean cubrioTodo = resto.stream()
                        .map(ConsumoDeCampana::consumo)
                        .reduce(BigDecimal.ZERO, BigDecimal::add)
                        .setScale(CENTAVOS, RoundingMode.HALF_UP)
                        .compareTo(f.monto())
                == 0;
        return LineasDeFactura.repartir(f.monto(), resto).stream()
                .map(l -> new Linea(l.campanaId(), mes, cubrioTodo ? l.consumo() : l.monto(), l.monto()));
    }

    private List<ConsumoDeCampana> faltante(YearMonth mes) {
        Map<UUID, BigDecimal> cobrado = facturados.getOrDefault(mes, List.of()).stream()
                .flatMap(f -> porCampana(mes, f))
                .collect(Collectors.toMap(Linea::campanaId, Linea::consumo, BigDecimal::add));
        // El tope es lo que le falta al mes entero: el reparto de un total viejo no puede cobrar un centavo de mas.
        BigDecimal resta = pendiente(mes);
        List<ConsumoDeCampana> lineas = new ArrayList<>();
        for (ConsumoDeCampana c : consumos.get(mes)) {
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
