package bo.aportaya.publicidad.dominio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** MKT Ola 1 · el promedio que comparten la tienda (L1) y las resenas (L2): correcto, limite e invalido. */
class CalificacionAgregadaTest {

    @Test
    @DisplayName("correcto: 4, 5 y 5 estrellas promedian 4.7 con tres resenas y suma 14")
    void promedioConUnDecimal() {
        var agregado = new CalificacionAgregada(0, 0, 0, 1, 2);
        assertThat(agregado.cantidad()).isEqualTo(3);
        assertThat(agregado.suma()).isEqualTo(14);
        assertThat(agregado.promedio()).contains("4.7");
    }

    @Test
    @DisplayName("limite: sin resenas no hay promedio, y 4.25 redondea HALF_UP a 4.3")
    void bordes() {
        assertThat(CalificacionAgregada.vacia().promedio()).isEmpty();
        assertThat(CalificacionAgregada.vacia().cantidad()).isZero();
        assertThat(new CalificacionAgregada(0, 0, 1, 1, 2).promedio()).contains("4.3"); // 17 / 4 = 4.25
        assertThat(new CalificacionAgregada(1, 0, 0, 0, 0).promedio()).contains("1.0");
        assertThat(new CalificacionAgregada(0, 0, 0, 0, 1).promedioParaComparar())
                .contains(new BigDecimal("5.0"));
    }

    @Test
    @DisplayName("invalido: un conteo negativo no construye un agregado")
    void conteoNegativo() {
        assertThatThrownBy(() -> new CalificacionAgregada(0, -1, 0, 0, 0)).isInstanceOf(IllegalArgumentException.class);
    }
}
