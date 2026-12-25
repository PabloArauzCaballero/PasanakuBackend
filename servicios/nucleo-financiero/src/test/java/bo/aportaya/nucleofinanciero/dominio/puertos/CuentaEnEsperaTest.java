package bo.aportaya.nucleofinanciero.dominio.puertos;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** La espera de 24 horas de una cuenta de cobro nueva (decision del usuario, 2026-12-25), en el borde. */
class CuentaEnEsperaTest {

    @ParameterizedTest(name = "a {0} de verificada, en espera = {1}")
    @CsvSource({"PT0S, true", "PT23H59M, true", "PT23H59M59.999S, true", "PT24H, false", "PT24H1S, false"})
    @DisplayName("limite: a las 23:59 todavia espera; a las 24:00 exactas ya puede recibir")
    void borde(Duration pasado, boolean enEspera) {
        var verificada = OffsetDateTime.parse("2026-12-25T10:00:00-04:00");
        var cuenta = new CuentaDeCobro.Cuenta(
                UUID.randomUUID(),
                "Banco Sintetico",
                "****4321",
                "BOB",
                "VERIFICADA",
                Optional.of(verificada.plus(Duration.ofDays(1))));

        assertThat(cuenta.enEspera(verificada.plus(pasado))).isEqualTo(enEspera);
    }
}
