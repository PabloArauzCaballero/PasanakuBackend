package bo.aportaya.publicidad.dominio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.publicidad.dominio.LineasDeFactura.ConsumoDeCampana;
import bo.aportaya.publicidad.dominio.LineasDeFactura.Linea;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-114 · la suma de las lineas es el total, siempre, y el centavo que sobra tiene dueno. */
class LineasDeFacturaTest {

    private static ConsumoDeCampana campana(int n, String consumo) {
        return new ConsumoDeCampana(new UUID(0, n), new BigDecimal(consumo));
    }

    private static BigDecimal suma(List<Linea> lineas) {
        return lineas.stream().map(Linea::monto).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    @Test
    @DisplayName("Correcto: sin residuo, cada campana paga lo suyo")
    void exacto() {
        var lineas = LineasDeFactura.repartir(new BigDecimal("30.00"), List.of(campana(1, "10"), campana(2, "20")));
        assertThat(lineas).extracting(Linea::monto).containsExactly(new BigDecimal("20.00"), new BigDecimal("10.00"));
    }

    @Test
    @DisplayName("Limite: tres iguales en 0.10 dejan 0.04, 0.03 y 0.03, y el orden de entrada no lo cambia")
    void residuoDeterminista() {
        var consumos = new ArrayList<>(List.of(campana(1, "0.0333"), campana(2, "0.0333"), campana(3, "0.0333")));
        var una = LineasDeFactura.repartir(new BigDecimal("0.10"), consumos);
        Collections.reverse(consumos);
        assertThat(LineasDeFactura.repartir(new BigDecimal("0.10"), consumos)).isEqualTo(una);
        assertThat(una)
                .extracting(Linea::monto)
                .containsExactly(new BigDecimal("0.04"), new BigDecimal("0.03"), new BigDecimal("0.03"));
        assertThat(una.get(0).campanaId()).isEqualTo(new UUID(0, 1));
    }

    @Test
    @DisplayName("Limite: con cualquier cantidad de campanas y consumos de cuatro decimales, la suma es el total")
    void siempreCuadra() {
        for (int cuantas = 1; cuantas <= 60; cuantas++) {
            var consumos = new ArrayList<ConsumoDeCampana>();
            BigDecimal bruto = BigDecimal.ZERO;
            for (int i = 1; i <= cuantas; i++) {
                var consumo = BigDecimal.valueOf((i * 7919L) % 10_007 + 1, 4);
                consumos.add(new ConsumoDeCampana(new UUID(0, i), consumo));
                bruto = bruto.add(consumo);
            }
            var total = new ConsumoDelPeriodo(bruto, BigDecimal.ZERO).aFacturar();
            var lineas = LineasDeFactura.repartir(total, consumos);
            assertThat(suma(lineas)).as("%s campanas", cuantas).isEqualByComparingTo(total);
            assertThat(lineas).allMatch(l -> l.monto().signum() >= 0);
        }
    }

    @Test
    @DisplayName("Invalido: sin consumo, con total cero o con un consumo negativo no hay reparto")
    void invalido() {
        assertThatThrownBy(() -> LineasDeFactura.repartir(BigDecimal.ONE, List.of()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> LineasDeFactura.repartir(BigDecimal.ZERO, List.of(campana(1, "1"))))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> LineasDeFactura.repartir(BigDecimal.ONE, List.of(campana(1, "2"), campana(2, "-1"))))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
