package bo.aportaya.publicidad.dominio;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.publicidad.dominio.ConsumoSinFacturar.Facturado;
import bo.aportaya.publicidad.dominio.LineasDeFactura.ConsumoDeCampana;
import bo.aportaya.publicidad.dominio.LineasDeFactura.Linea;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-114 · nada consumido se pierde y nada se cobra dos veces. */
class ConsumoSinFacturarTest {

    private static final YearMonth ENERO = YearMonth.of(2026, 1);
    private static final YearMonth FEBRERO = YearMonth.of(2026, 2);
    private static final YearMonth MARZO = YearMonth.of(2026, 3);
    private static final UUID A = new UUID(0, 1);
    private static final UUID B = new UUID(0, 2);

    private static ConsumoDeCampana consumo(UUID campana, YearMonth mes, String importe) {
        return new ConsumoDeCampana(campana, mes, new BigDecimal(importe));
    }

    private static Facturado linea(YearMonth factura, YearMonth mes, UUID campana, String importe) {
        return new Facturado(factura, mes, campana, new BigDecimal(importe), new BigDecimal(importe));
    }

    private static BigDecimal suma(List<Linea> lineas) {
        return lineas.stream().map(Linea::monto).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    @Test
    @DisplayName("lo que entro despues de facturar un mes va en la factura siguiente, con su mes")
    void atraso() {
        var cuenta = new ConsumoSinFacturar(
                List.of(consumo(A, ENERO, "200"), consumo(A, FEBRERO, "30")), List.of(linea(ENERO, ENERO, A, "100")));

        assertThat(cuenta.paraLaFacturaDe(FEBRERO))
                .extracting(l -> l.mes() + " " + l.monto())
                .containsExactlyInAnyOrder("2026-01 100.00", "2026-02 30.00");
        assertThat(cuenta.paraLaFacturaDe(ENERO)).as("enero ya se liquido").isEmpty();
    }

    @Test
    @DisplayName("un mes anterior que nadie liquido no se cuela en la factura de otro: tiene la suya")
    void sinLiquidar() {
        var cuenta = new ConsumoSinFacturar(List.of(consumo(A, ENERO, "50"), consumo(A, FEBRERO, "30")), List.of());
        assertThat(cuenta.paraLaFacturaDe(FEBRERO))
                .extracting(l -> l.mes() + " " + l.monto())
                .containsExactly("2026-02 30.00");
        assertThat(cuenta.queNoCierranHasta(FEBRERO))
                .extracting(ConsumoSinFacturar.Mes::liquidado)
                .containsExactly(false, false);
    }

    @Test
    @DisplayName("un mes facturado solo con atraso queda liquidado: su propio consumo tardio va en el siguiente")
    void mesFacturadoSoloConAtraso() {
        var cuenta = new ConsumoSinFacturar(
                List.of(consumo(A, ENERO, "200"), consumo(B, FEBRERO, "7")),
                List.of(linea(ENERO, ENERO, A, "100"), linea(FEBRERO, ENERO, A, "100")));
        assertThat(cuenta.paraLaFacturaDe(MARZO))
                .extracting(l -> l.campanaId() + " " + l.mes() + " " + l.monto())
                .containsExactly(B + " 2026-02 7.00");
    }

    @Test
    @DisplayName("una factura de antes sin lineas: su redondeo no es consumo pendiente, lo que falta si")
    void totalSinLineas() {
        var redondeo = new ConsumoSinFacturar(
                List.of(consumo(A, ENERO, "10.0040")), List.of(linea(ENERO, ENERO, null, "10.00")));
        assertThat(redondeo.paraLaFacturaDe(FEBRERO)).isEmpty();
        assertThat(redondeo.queNoCierranHasta(ENERO)).isEmpty();

        var falta = new ConsumoSinFacturar(
                List.of(consumo(A, ENERO, "150"), consumo(B, ENERO, "50")),
                List.of(linea(ENERO, ENERO, null, "100.00")));
        assertThat(suma(falta.paraLaFacturaDe(FEBRERO))).isEqualByComparingTo("100");
    }

    @Test
    @DisplayName("lo facturado de mas aparece con signo y no se devuelve en otra factura")
    void deMas() {
        var cuenta =
                new ConsumoSinFacturar(List.of(consumo(A, ENERO, "80")), List.of(linea(ENERO, ENERO, null, "100.00")));
        assertThat(cuenta.facturadaDeMas()).isTrue();
        assertThat(cuenta.queNoCierranHasta(ENERO).get(0).pendiente()).isEqualByComparingTo("-20");
    }

    /** Factura cada mes con lo que haya, y devuelve todo lo cobrado. */
    private static List<Facturado> facturarHasta(
            YearMonth ultimo, List<ConsumoDeCampana> consumos, List<Facturado> antes) {
        List<Facturado> cobrado = new ArrayList<>(antes);
        for (YearMonth mes = ENERO; !mes.isAfter(ultimo); mes = mes.plusMonths(1)) {
            YearMonth factura = mes;
            var hasta = consumos.stream().filter(c -> !c.mes().isAfter(factura)).toList();
            new ConsumoSinFacturar(hasta, List.copyOf(cobrado))
                    .paraLaFacturaDe(factura)
                    .forEach(l -> cobrado.add(new Facturado(factura, l.mes(), l.campanaId(), l.consumo(), l.monto())));
        }
        return cobrado;
    }

    private static BigDecimal cobradoDe(List<Facturado> cobrado, UUID campana) {
        return cobrado.stream()
                .filter(f -> campana.equals(f.campanaId()))
                .map(Facturado::monto)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    @Test
    @DisplayName("cuadre: una campana de tres meses a 0,0001 la vista factura su gasto redondeado una vez, no tres")
    void tresMesesDeFracciones() {
        // 150 vistas por mes: 0,0150 cada uno. Redondeando mes a mes daria 0,06; el gasto es 0,0450.
        var consumos = List.of(consumo(A, ENERO, "0.0150"), consumo(A, FEBRERO, "0.0150"), consumo(A, MARZO, "0.0150"));
        assertThat(cobradoDe(facturarHasta(MARZO, consumos, List.of()), A)).isEqualByComparingTo("0.05");

        // 40 vistas por mes no llegan a medio centavo: esperan juntas y se cobran cuando alcanzan.
        var pocas = List.of(consumo(A, ENERO, "0.0040"), consumo(A, FEBRERO, "0.0040"), consumo(A, MARZO, "0.0040"));
        var cobrado = facturarHasta(MARZO, pocas, List.of());
        assertThat(cobradoDe(cobrado, A)).isEqualByComparingTo("0.01");
        assertThat(cobrado.stream().map(Facturado::consumo).reduce(BigDecimal.ZERO, BigDecimal::add))
                .as("enero y febrero salen en febrero; marzo espera el centavo siguiente")
                .isEqualByComparingTo("0.0080");
    }

    @Test
    @DisplayName(
            "cuadre: con fracciones y consumo tardio, ninguna campana pasa su gasto al centavo ni la cuenta el suyo")
    void nuncaDeMas() {
        var azar = new Sucesion();
        for (int vuelta = 0; vuelta < 400; vuelta++) {
            List<ConsumoDeCampana> consumos = new ArrayList<>();
            for (UUID campana : List.of(A, B, new UUID(0, 3))) {
                for (int mes = 0; mes < 5; mes++) {
                    int tope = vuelta % 2 == 0 ? 400 : 90_000;
                    consumos.add(new ConsumoDeCampana(
                            campana, ENERO.plusMonths(mes), BigDecimal.valueOf(azar.menorQue(tope), 4)));
                }
            }
            List<Facturado> antes = List.of();
            if (vuelta % 4 >= 2) {
                // Enero ya estaba facturado, con una parte de lo que termino consumiendo.
                antes = facturarHasta(
                        ENERO,
                        consumos.stream()
                                .map(c -> new ConsumoDeCampana(
                                        c.campanaId(),
                                        c.mes(),
                                        c.consumo().divide(BigDecimal.TWO, 4, RoundingMode.DOWN)))
                                .toList(),
                        List.of());
            }
            var cobrado = facturarHasta(ENERO.plusMonths(4), consumos, antes);
            BigDecimal gasto = BigDecimal.ZERO;
            for (UUID campana : List.of(A, B, new UUID(0, 3))) {
                BigDecimal suyo = consumos.stream()
                        .filter(c -> c.campanaId().equals(campana))
                        .map(ConsumoDeCampana::consumo)
                        .reduce(BigDecimal.ZERO, BigDecimal::add);
                gasto = gasto.add(suyo);
                assertThat(cobradoDe(cobrado, campana))
                        .as("vuelta %d, campana %s", vuelta, campana)
                        .isLessThanOrEqualTo(suyo.setScale(2, RoundingMode.UP));
            }
            BigDecimal total = cobrado.stream().map(Facturado::monto).reduce(BigDecimal.ZERO, BigDecimal::add);
            assertThat(total).as("vuelta %d", vuelta).isLessThanOrEqualTo(gasto.setScale(2, RoundingMode.HALF_UP));
            assertThat(gasto.subtract(total))
                    .as("vuelta %d, sin cobrar", vuelta)
                    .isLessThan(new BigDecimal("0.02"));
        }
    }

    @Test
    @DisplayName(
            "cuadre: lo atrasado de una factura vieja sin lineas se cobra una vez, aunque se liquiden varios meses despues")
    void viejaConVariasDespues() {
        var consumos = List.of(
                consumo(A, ENERO, "140"),
                consumo(A, FEBRERO, "10"),
                consumo(A, MARZO, "5"),
                consumo(A, MARZO.plusMonths(1), "7"));
        var cobrado = facturarHasta(MARZO.plusMonths(1), consumos, List.of(linea(ENERO, ENERO, null, "100.00")));
        assertThat(cobrado)
                .extracting(f -> f.factura() + " " + f.mes() + " " + f.monto().setScale(2))
                .containsExactlyInAnyOrder(
                        "2026-01 2026-01 100.00",
                        "2026-02 2026-01 40.00",
                        "2026-02 2026-02 10.00",
                        "2026-03 2026-03 5.00",
                        "2026-04 2026-04 7.00");
    }

    @Test
    @DisplayName(
            "cuadre: facturas viejas sin lineas, meses salteados y consumo que llega entre liquidaciones no cobran de mas ni pierden nada")
    void conFacturasViejas() {
        var azar = new Sucesion();
        List<UUID> campanas = List.of(A, B, new UUID(0, 3));
        for (int vuelta = 0; vuelta < 3000; vuelta++) {
            int tope = vuelta % 2 == 0 ? 400 : 90_000;
            Map<String, ConsumoDeCampana> consumos = new TreeMap<>();
            List<Facturado> cobrado = new ArrayList<>();
            int viejas = 1 + azar.menorQue(3);
            for (int m = 0; m < viejas; m++) {
                YearMonth mes = ENERO.plusMonths(m);
                consumir(consumos, campanas, mes, tope, azar);
                BigDecimal total = gastado(consumos, mes).setScale(2, RoundingMode.HALF_UP);
                if (total.signum() > 0) {
                    cobrado.add(new Facturado(mes, mes, null, total, total));
                }
            }
            for (int m = viejas; m < viejas + 4; m++) {
                YearMonth mes = ENERO.plusMonths(m);
                consumir(consumos, campanas, mes, tope, azar);
                // Y algo mas en un mes cualquiera de los que ya pasaron.
                consumir(consumos, campanas, ENERO.plusMonths(azar.menorQue(m)), tope, azar);
                if (azar.menorQue(4) > 0) {
                    new ConsumoSinFacturar(List.copyOf(consumos.values()), List.copyOf(cobrado))
                            .paraLaFacturaDe(mes)
                            .forEach(l ->
                                    cobrado.add(new Facturado(mes, l.mes(), l.campanaId(), l.consumo(), l.monto())));
                }
                assertThat(suma(cobrado.stream()
                                .map(f -> new Linea(null, null, f.consumo(), f.monto()))
                                .toList()))
                        .as("vuelta %d, mes %s: nunca de mas", vuelta, mes)
                        .isLessThanOrEqualTo(gastado(consumos, null)
                                .add(new BigDecimal("0.005").multiply(BigDecimal.valueOf(viejas))));
            }
            var ultimo = new ConsumoSinFacturar(List.copyOf(consumos.values()), List.copyOf(cobrado));
            BigDecimal pendiente = ultimo.queNoCierranHasta(ENERO.plusYears(1)).stream()
                    .map(ConsumoSinFacturar.Mes::pendiente)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            assertThat(gastado(consumos, null)
                            .subtract(pendiente)
                            .subtract(cobrado.stream().map(Facturado::monto).reduce(BigDecimal.ZERO, BigDecimal::add))
                            .abs())
                    .as("vuelta %d: consumido = facturado + pendiente", vuelta)
                    .isLessThan(new BigDecimal("0.05"));
        }
    }

    private static void consumir(
            Map<String, ConsumoDeCampana> consumos, List<UUID> campanas, YearMonth mes, int tope, Sucesion azar) {
        for (UUID campana : campanas) {
            consumos.merge(
                    mes + "|" + campana,
                    new ConsumoDeCampana(campana, mes, BigDecimal.valueOf(azar.menorQue(tope), 4)),
                    (a, b) -> new ConsumoDeCampana(campana, mes, a.consumo().add(b.consumo())));
        }
    }

    private static BigDecimal gastado(Map<String, ConsumoDeCampana> consumos, YearMonth mes) {
        return consumos.values().stream()
                .filter(c -> mes == null || c.mes().equals(mes))
                .map(ConsumoDeCampana::consumo)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** Numeros variados y siempre los mismos: si una vuelta falla, vuelve a fallar. */
    private static final class Sucesion {
        private long actual = 20_261_225;

        int menorQue(int tope) {
            actual = (actual * 1_103_515_245L + 12_345L) & 0x7fff_ffffL;
            return (int) (actual % tope);
        }
    }
}
