package bo.aportaya.publicidad.dominio;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.publicidad.dominio.ConsumoSinFacturar.Facturado;
import bo.aportaya.publicidad.dominio.LineasDeFactura.ConsumoDeCampana;
import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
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
        return new Facturado(factura, mes, campana, new BigDecimal(importe));
    }

    private static BigDecimal suma(List<ConsumoDeCampana> lineas) {
        return lineas.stream().map(ConsumoDeCampana::consumo).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    @Test
    @DisplayName("lo que entro despues de facturar un mes va en la factura siguiente, con su mes")
    void atraso() {
        var cuenta = new ConsumoSinFacturar(
                List.of(consumo(A, ENERO, "200"), consumo(A, FEBRERO, "30")), List.of(linea(ENERO, ENERO, A, "100")));

        assertThat(cuenta.paraLaFacturaDe(FEBRERO))
                .containsExactlyInAnyOrder(consumo(A, ENERO, "100"), consumo(A, FEBRERO, "30"));
        assertThat(cuenta.paraLaFacturaDe(ENERO)).as("enero ya se liquido").isEmpty();
    }

    @Test
    @DisplayName("un mes anterior que nadie liquido no se cuela en la factura de otro: tiene la suya")
    void sinLiquidar() {
        var cuenta = new ConsumoSinFacturar(List.of(consumo(A, ENERO, "50"), consumo(A, FEBRERO, "30")), List.of());
        assertThat(cuenta.paraLaFacturaDe(FEBRERO)).containsExactly(consumo(A, FEBRERO, "30"));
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
        assertThat(cuenta.paraLaFacturaDe(MARZO)).containsExactly(consumo(B, FEBRERO, "7"));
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
        assertThat(cuenta.paraLaFacturaDe(FEBRERO)).isEmpty();
        assertThat(cuenta.queNoCierranHasta(ENERO).get(0).pendiente()).isEqualByComparingTo("-20");
    }

    @Test
    @DisplayName(
            "cuadre: con consumo que llega tarde una y otra vez, lo facturado termina siendo lo consumido, sin pasarse")
    void cuadraSiempre() {
        var azar = new Sucesion();
        for (int vuelta = 0; vuelta < 300; vuelta++) {
            boolean sinLineas = vuelta % 2 == 0;
            var a = BigDecimal.valueOf(1 + azar.menorQue(500_000), 4);
            var b = BigDecimal.valueOf(1 + azar.menorQue(500_000), 4);
            List<Facturado> facturado = new ArrayList<>();
            if (sinLineas) {
                facturado.add(new Facturado(
                        ENERO,
                        ENERO,
                        null,
                        a.add(b).setScale(2, java.math.RoundingMode.HALF_UP).max(new BigDecimal("0.01"))));
            } else {
                facturado.add(new Facturado(ENERO, ENERO, A, a));
                facturado.add(new Facturado(ENERO, ENERO, B, b));
            }
            for (int mes = 1; mes <= 4; mes++) {
                a = a.add(BigDecimal.valueOf(azar.menorQue(90_000), 4));
                b = b.add(BigDecimal.valueOf(azar.menorQue(90_000), 4));
                var cuenta = new ConsumoSinFacturar(
                        List.of(new ConsumoDeCampana(A, ENERO, a), new ConsumoDeCampana(B, ENERO, b)), facturado);
                YearMonth siguiente = ENERO.plusMonths(mes);
                for (var linea : cuenta.paraLaFacturaDe(siguiente)) {
                    facturado.add(new Facturado(siguiente, linea.mes(), linea.campanaId(), linea.consumo()));
                }
                var cobrado = facturado.stream().map(Facturado::monto).reduce(BigDecimal.ZERO, BigDecimal::add);
                assertThat(a.add(b).subtract(cobrado).abs())
                        .as("vuelta %d, mes %d", vuelta, mes)
                        .isLessThanOrEqualTo(new BigDecimal(sinLineas ? "0.005" : "0"));
            }
        }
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
