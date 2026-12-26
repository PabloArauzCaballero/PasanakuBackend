package bo.aportaya.erp.dominio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.Moneda;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** ADR-096 · Lo que un hecho contable no puede decir. */
class HechoContableTest {

    private static HechoContable con(Map<String, BigDecimal> conceptos) {
        return new HechoContable(
                HechoContable.Tipo.FACTURA_APROBADA,
                UUID.randomUUID(),
                LocalDate.of(2026, 12, 25),
                Moneda.BOB,
                conceptos,
                Optional.empty(),
                Optional.empty(),
                Optional.empty());
    }

    @Test
    @DisplayName("Correcto: el detalle que suma el total viaja con dos decimales")
    void detalleQueCierra() {
        var hecho = con(Map.of(
                "TOTAL", new BigDecimal("100"), "NETO", new BigDecimal("66.67"), "IMPUESTO", new BigDecimal("33.33")));
        assertThat(hecho.conceptosComoTexto())
                .containsEntry("TOTAL", "100.00")
                .containsEntry("NETO", "66.67")
                .containsEntry("IMPUESTO", "33.33");
    }

    @Test
    @DisplayName("Limite: un centavo de diferencia entre el detalle y el total se rechaza")
    void detalleQueNoCierra() {
        assertThatThrownBy(() -> con(Map.of(
                        "TOTAL", new BigDecimal("100.00"),
                        "NETO", new BigDecimal("66.67"),
                        "IMPUESTO", new BigDecimal("33.34"))))
                .hasMessageContaining("no suma");
    }

    @ParameterizedTest(name = "TOTAL = {0}")
    @DisplayName("Invalido: cero, negativo o con mas de dos decimales")
    @ValueSource(strings = {"0.00", "-1.00", "99.996"})
    void importeInvalido(String total) {
        assertThatThrownBy(() -> con(Map.of("TOTAL", new BigDecimal(total)))).hasMessageContaining("importe");
    }

    @Test
    @DisplayName("Invalido: sin total")
    void sinTotal() {
        assertThatThrownBy(() -> con(Map.of("NETO", BigDecimal.TEN))).hasMessageContaining("total");
    }
}
