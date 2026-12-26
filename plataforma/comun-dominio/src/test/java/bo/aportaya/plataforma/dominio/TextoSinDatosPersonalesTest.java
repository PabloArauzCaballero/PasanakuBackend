package bo.aportaya.plataforma.dominio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import java.time.Duration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** Datos sinteticos. */
class TextoSinDatosPersonalesTest {

    @ParameterizedTest
    @CsvSource(
            delimiter = '|',
            value = {
                "El CI 1234567 LP no coincide|El CI ••• LP no coincide",
                "CI:1234567-1A vencido|CI:••• vencido",
                "carnet 1.234.567|carnet •••",
                "cuenta 1000-2345 6789 del banco|cuenta ••• del banco",
                "llamar al 7123.4567|llamar al •••",
                "llamar al 712.34.567|llamar al •••",
                "llamar al 7123/4567|llamar al •••",
                "llamar al 7123  4567|llamar al •••",
                "llamar al 7123\u00A04567|llamar al •••",
                "cuenta 4021.5678.9012|cuenta •••",
                "a josé.peña@correo.example.test|a •••",
                "llamar al 7123-45-67|llamar al •••",
                "llamar al 71.23.45.67|llamar al •••",
                "llamar al 712/345/67|llamar al •••",
                "llamar al 1234.5678|llamar al •••",
                "carnet 1234567.1 vencido|carnet ••• vencido",
                "carnet 1234567,5 vencido|carnet ••• vencido",
                "llamar al +591 71234567|llamar al •••",
                "llamar al 7123-4567|llamar al •••",
                "7123 4567juana@correo.example.test|••••••",
                "escribio juana.p@correo.example.test hoy|escribio ••• hoy"
            })
    @DisplayName("correcto: documento, cuenta, telefono y correo quedan tapados y el resto se lee")
    void tapa(String escrito, String esperado) {
        assertThat(TextoSinDatosPersonales.de(escrito)).isEqualTo(esperado);
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "asiento 0f6199ea-0000-4000-8000-000000000001 corregido",
                "desde 2026-12-25 hasta 2026-12-25T10:15:30.123Z",
                "importe 15000.00 BOB",
                "importe 1.234.567,50 y 1,234,567.50.",
                "R-UIF-14: resolucion del oficial de cumplimiento",
                "4 cuotas de 1200"
            })
    @DisplayName("limite: identificadores, fechas, importes con decimales y numeros cortos se conservan")
    void conserva(String escrito) {
        assertThat(TextoSinDatosPersonales.de(escrito)).isEqualTo(escrito);
    }

    @Test
    @DisplayName("invalido: nulo y vacio pasan como estan, y tapar dos veces no cambia nada")
    void bordes() {
        assertThat(TextoSinDatosPersonales.de(null)).isNull();
        assertThat(TextoSinDatosPersonales.de("")).isEmpty();
        String una = TextoSinDatosPersonales.de("CI 1234567");
        assertThat(TextoSinDatosPersonales.de(una)).isEqualTo(una);
    }

    @Test
    @DisplayName("limite: un texto larguisimo no desborda la pila")
    void larguisimo() {
        assertThat(TextoSinDatosPersonales.de("1 ".repeat(50_000)))
                .startsWith("•••")
                .doesNotContain("1");
        assertThat(TextoSinDatosPersonales.de("a@" + "b.".repeat(50_000) + "c")).isEqualTo("•••");
    }

    @Test
    @DisplayName("limite: el tiempo crece con el largo, no con su cuadrado, aunque no haya ninguna arroba")
    void largoSinArroba() {
        assertTimeoutPreemptively(
                Duration.ofSeconds(5), () -> assertThat(TextoSinDatosPersonales.de("a.".repeat(500_000)))
                        .hasSize(1_000_000));
    }
}
