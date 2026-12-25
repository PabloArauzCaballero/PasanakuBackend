package bo.aportaya.cumplimiento.dominio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class CotizacionDelDolarTest {

    private static CotizacionDelDolar a(String valor) {
        return new CotizacionDelDolar(null, new BigDecimal(valor), LocalDate.of(2026, 11, 10), "BCB");
    }

    @Test
    @DisplayName("correcto: divide por la oficial y conserva con cual lo hizo")
    void divide() {
        var medido = a("6.96").convertir(new BigDecimal("6960.00"));
        assertThat(medido.monto()).isEqualTo(new BigDecimal("1000.00"));
        assertThat(medido.tasa()).isEqualByComparingTo("6.96");
        assertThat(medido.cotizacion().fecha()).isEqualTo(LocalDate.of(2026, 11, 10));
    }

    @Test
    @DisplayName("limite: medio centavo exacto va al par, y un centavo de boliviano no se pierde en una excepcion")
    void redondeo() {
        assertThat(a("2").convertir(new BigDecimal("0.01")).monto()).isEqualTo(new BigDecimal("0.00"));
        assertThat(a("2").convertir(new BigDecimal("0.03")).monto()).isEqualTo(new BigDecimal("0.02"));
        assertThat(a("6.96").convertir(new BigDecimal("100.00")).monto()).isEqualTo(new BigDecimal("14.37"));
    }

    @Test
    @DisplayName("invalido: sin valor, en cero o negativa no hay conversion")
    void sinValor() {
        assertThatThrownBy(() -> a("0")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> a("-1")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new CotizacionDelDolar(null, null, LocalDate.of(2026, 11, 10), "BCB"))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
