package bo.aportaya.nucleofinanciero.dominio;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** CU-193 · un detalle que una planilla podria ejecutar sale como texto; uno comun sale igual. */
class CsvDelLibroTest {

    private static String detalle(String glosa) {
        var asiento = new AsientoDelLibro(
                UUID.randomUUID(),
                7,
                OffsetDateTime.parse("2026-12-10T12:00:00Z"),
                glosa,
                "AJUSTE",
                UUID.randomUUID(),
                Optional.empty(),
                "CONFIRMADO",
                Optional.empty(),
                Optional.empty(),
                Optional.empty());
        String fila = new String(CsvDelLibro.escribir(List.of(asiento), Map.of(), Map.of()), StandardCharsets.UTF_8)
                .split("\r\n", 2)[1];
        return fila.substring(fila.indexOf("08:00:00,") + "08:00:00,".length(), fila.indexOf(",VIGENTE"));
    }

    @ParameterizedTest
    @DisplayName(
            "rechaza · formulas, tambien con espacios o caracteres invisibles delante y con signos de ancho completo")
    @ValueSource(
            strings = {
                "=1+1",
                "+1",
                "-1",
                "@SUM(A1)",
                " =1+1",
                "\u00A0=1+1",
                "\u200B=1+1",
                "\uFEFF@x",
                "\uFF1D1",
                "\uFF0B1",
                "\uFF0D1",
                "\uFF201"
            })
    void neutraliza(String glosa) {
        assertThat(detalle(glosa)).isEqualTo("'" + glosa);
    }

    @ParameterizedTest
    @DisplayName("rechaza · la formula escondida despues de un separador: quien abre el archivo elige cual es")
    @CsvSource(
            delimiter = '~',
            value = {"pago;=1+1~pago;'=1+1", "pago, @x~pago, '@x", "a|+1~a|'+1", "=1;=2~'=1;'=2", "a; b-c~a; b-c"})
    void neutralizaAdentro(String glosa, String esperado) {
        // Con un separador adentro, la celda va entre comillas (RFC 4180).
        assertThat(detalle(glosa)).isIn(esperado, "\"" + esperado + "\"");
    }

    @ParameterizedTest
    @DisplayName("un detalle comun no se toca, aunque lleve signos adentro")
    @ValueSource(strings = {"Retiro de saldo - orden 1", " Recarga", "A=B", "", "Año 2026"})
    void respeta(String glosa) {
        assertThat(detalle(glosa)).isEqualTo(glosa);
    }
}
