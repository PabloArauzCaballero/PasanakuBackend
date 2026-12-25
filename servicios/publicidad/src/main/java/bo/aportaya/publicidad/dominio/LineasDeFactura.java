package bo.aportaya.publicidad.dominio;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * CU-114 · cuanto de la factura es de cada campana. Puro.
 *
 * <p>El total ya viene redondeado una sola vez ({@link ConsumoDelPeriodo#aFacturar}). Se reparte por piso segun lo que
 * consumio cada campana, y los centavos que sobran van de a uno a las de mayor consumo; a igual consumo, por
 * identificador. Es la misma regla de {@code ResiduoDeRedondeo} de garantia: el residuo nunca se pierde (regla 91.6.5) y
 * dos corridas dan lo mismo. La suma de las lineas es siempre el total.
 */
public final class LineasDeFactura {

    private static final int CENTAVOS = 2;
    private static final BigDecimal CENTAVO = BigDecimal.ONE.movePointLeft(CENTAVOS);

    private LineasDeFactura() {}

    /** {@code mes}: de cuando es el consumo. Vacio, el mes de la factura. */
    public record ConsumoDeCampana(UUID campanaId, YearMonth mes, BigDecimal consumo) {
        public ConsumoDeCampana(UUID campanaId, BigDecimal consumo) {
            this(campanaId, null, consumo);
        }
    }

    public record Linea(UUID campanaId, YearMonth mes, BigDecimal consumo, BigDecimal monto) {}

    public static List<Linea> repartir(BigDecimal total, List<ConsumoDeCampana> consumos) {
        BigDecimal suma = consumos.stream().map(ConsumoDeCampana::consumo).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (total.signum() <= 0 || suma.signum() <= 0) {
            throw new IllegalArgumentException("Una factura reparte un total mayor que cero entre lo consumido");
        }
        if (consumos.stream().anyMatch(c -> c.consumo().signum() < 0)) {
            throw new IllegalArgumentException("El consumo de una campana no es negativo");
        }
        List<ConsumoDeCampana> orden = consumos.stream()
                .filter(c -> c.consumo().signum() > 0)
                .sorted(Comparator.comparing(ConsumoDeCampana::consumo)
                        .reversed()
                        .thenComparing(c -> c.campanaId() + "|" + c.mes()))
                .toList();
        List<BigDecimal> montos = new ArrayList<>();
        BigDecimal repartido = BigDecimal.ZERO;
        for (ConsumoDeCampana c : orden) {
            BigDecimal piso = total.multiply(c.consumo()).divide(suma, CENTAVOS, RoundingMode.DOWN);
            montos.add(piso);
            repartido = repartido.add(piso);
        }
        // Por piso falta menos de un centavo por campana: alcanza con una vuelta.
        int sobran = total.subtract(repartido).divide(CENTAVO).intValueExact();
        List<Linea> lineas = new ArrayList<>();
        for (int i = 0; i < orden.size(); i++) {
            BigDecimal monto = i < sobran ? montos.get(i).add(CENTAVO) : montos.get(i);
            lineas.add(new Linea(
                    orden.get(i).campanaId(), orden.get(i).mes(), orden.get(i).consumo(), monto));
        }
        return List.copyOf(lineas);
    }
}
