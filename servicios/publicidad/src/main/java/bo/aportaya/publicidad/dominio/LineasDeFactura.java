package bo.aportaya.publicidad.dominio;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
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

    /** Lo que las facturas anteriores ya cobraron a una campana. */
    public record Cobrado(BigDecimal consumo, BigDecimal monto) {
        static final Cobrado NADA = new Cobrado(BigDecimal.ZERO, BigDecimal.ZERO);

        Cobrado mas(Cobrado otro) {
            return new Cobrado(consumo.add(otro.consumo), monto.add(otro.monto));
        }
    }

    /**
     * Las lineas de una factura cuyo importe es el acumulado de la cuenta, redondeado una vez, menos lo ya facturado. Asi la
     * suma de las facturas nunca pasa lo gastado al centavo, y ninguna campana pasa su propio gasto redondeado hacia arriba:
     * como el presupuesto va en centavos, tampoco pasa su presupuesto. Vacia si todavia no llega a un centavo.
     */
    public static List<Linea> porAcumulado(List<ConsumoDeCampana> aCobrar, Map<UUID, Cobrado> antes) {
        Cobrado previo = antes.values().stream().reduce(Cobrado.NADA, Cobrado::mas);
        BigDecimal nuevo = aCobrar.stream().map(ConsumoDeCampana::consumo).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal resta = previo.consumo()
                .add(nuevo)
                .setScale(CENTAVOS, RoundingMode.HALF_UP)
                .subtract(previo.monto());
        if (resta.signum() <= 0 || aCobrar.isEmpty()) {
            return List.of();
        }
        Map<UUID, BigDecimal> acumulado = new TreeMap<>();
        antes.forEach((campana, cobrado) -> acumulado.put(campana, cobrado.consumo()));
        aCobrar.forEach(c -> acumulado.merge(c.campanaId(), c.consumo(), BigDecimal::add));
        List<UUID> orden = aCobrar.stream()
                .map(ConsumoDeCampana::campanaId)
                .distinct()
                .sorted(Comparator.comparing((UUID c) -> acumulado.get(c))
                        .reversed()
                        .thenComparing(UUID::toString))
                .toList();
        // Primero los centavos enteros de cada una; despues, los que falten, por la mitad superior.
        Map<UUID, BigDecimal> importe = new HashMap<>();
        for (RoundingMode modo : List.of(RoundingMode.DOWN, RoundingMode.UP)) {
            for (UUID campana : orden) {
                BigDecimal yaTiene = antes.getOrDefault(campana, Cobrado.NADA)
                        .monto()
                        .add(importe.getOrDefault(campana, BigDecimal.ZERO));
                BigDecimal toca = acumulado
                        .get(campana)
                        .setScale(CENTAVOS, modo)
                        .subtract(yaTiene)
                        .max(BigDecimal.ZERO)
                        .min(resta);
                importe.merge(campana, toca, BigDecimal::add);
                resta = resta.subtract(toca);
            }
        }
        // Si ninguna puede recibir un centavo mas sin pasar su gasto, queda para la factura siguiente: el acumulado lo
        // recuerda.
        boolean nadaQueCobrar = importe.values().stream().allMatch(i -> i.signum() == 0);
        return nadaQueCobrar ? List.of() : enLineas(aCobrar, importe);
    }

    /** El importe de una campana, entre los meses que se le cobran: los centavos enteros de cada uno y el resto al ultimo. */
    private static List<Linea> enLineas(List<ConsumoDeCampana> aCobrar, Map<UUID, BigDecimal> importe) {
        List<Linea> lineas = new ArrayList<>();
        importe.forEach((campana, total) -> {
            var suyos = aCobrar.stream()
                    .filter(c -> c.campanaId().equals(campana))
                    .sorted(Comparator.comparing(ConsumoDeCampana::mes))
                    .toList();
            BigDecimal resta = total;
            for (int i = 0; i < suyos.size(); i++) {
                var c = suyos.get(i);
                BigDecimal monto = i == suyos.size() - 1
                        ? resta
                        : c.consumo().setScale(CENTAVOS, RoundingMode.DOWN).min(resta);
                resta = resta.subtract(monto);
                lineas.add(new Linea(campana, c.mes(), c.consumo(), monto));
            }
        });
        return List.copyOf(lineas);
    }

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
