package bo.aportaya.auditoria.dominio;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** CU-189 · Lo que se guarda de un error y que se considera «el mismo error». Datos sinteticos. */
class ErrorDeClienteTest {

    private static ErrorDeCliente error(String version, String pantalla, String... pasos) {
        return ErrorDeCliente.limpio(
                "BACKOFFICE",
                version,
                "Chrome 131",
                pantalla,
                "TypeError",
                Optional.empty(),
                List.of(pasos),
                UUID.randomUUID(),
                Optional.empty(),
                1);
    }

    @ParameterizedTest
    @CsvSource({
        "/sistemas/outbox, /sistemas/outbox",
        "/, /",
        "/grupos/3fa85f64-5717-4562-b3fc-2c963f66afa6/turnos, /grupos/:id/turnos",
        "/usuarios/4821934?telefono=70011223, /usuarios/:id",
        "/g#/g/abc, /g",
        "/perfil/ana@ejemplo.test, /perfil/:id",
        "/perfil/Ana, /perfil/:id",
        "/acceso/qwertyuiopasdfghjklzxcvbnmqwertyuiopasdfghjklzx, /acceso/:id"
    })
    @DisplayName("la pantalla queda sin parametros y sin nada que identifique a alguien")
    void pantalla(String recibida, String guardada) {
        assertThat(error("1.0.0", recibida).pantalla()).isEqualTo(guardada);
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "No se encontro a Ana (70011223)",
                "abrir (https://app.ejemplo.test/x.js?token=abc:1:2)",
                "Saldo insuficiente: Bs 1.500,00",
                "Bearer eyJhbGciOi.eyJzdWIi.firma",
                ""
            })
    @DisplayName("un paso que no tiene forma de codigo se descarta entero")
    void pasoAjeno(String paso) {
        assertThat(error("1.0.0", "/", paso).pasos()).isEmpty();
    }

    @Test
    @DisplayName("limite · seis cifras seguidas se tapan; linea y columna quedan")
    void cifras() {
        assertThat(error("1.0.0", "/", "pagar4821934 (chunk.js:1:1234567)").pasos())
                .containsExactly("pagar# (chunk.js:1:1234567)");
    }

    @Test
    @DisplayName("la huella no cambia con la version, la linea ni la huella del build")
    void mismaHuella() {
        assertThat(error("1.0.0", "/a", "x.y (chunk-AbC_12-9.js:1:20)").huella())
                .isEqualTo(error("2.0.0", "/a", "z (chunk-ZZZZZZZZ.js:7:1)").huella());
    }

    @Test
    @DisplayName("otra pantalla es otro error")
    void otraHuella() {
        assertThat(error("1.0.0", "/a").huella())
                .isNotEqualTo(error("1.0.0", "/b").huella());
    }
}
