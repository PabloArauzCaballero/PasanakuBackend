package bo.aportaya.nucleofinanciero.dominio;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.nucleofinanciero.dominio.puertos.CuentaDeCobro;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** El borde de las 24 horas de una cuenta bancaria nueva: a las 23:59 espera, a las 24:00 exactas ya recibe. */
class EsperaDeCuentaNuevaTest {

    private static final OffsetDateTime VERIFICADA_EN = OffsetDateTime.parse("2026-12-30T10:00:00-04:00");

    private static CuentaDeCobro.Cuenta cuenta(Optional<OffsetDateTime> disponibleDesde) {
        return new CuentaDeCobro.Cuenta(UUID.randomUUID(), "BANCO", "****0000", "BOB", "VERIFICADA", disponibleDesde);
    }

    @Test
    @DisplayName("limite · a las 23:59 todavia espera y a las 24:00 exactas ya no")
    void borde() {
        var cuenta = cuenta(Optional.of(VERIFICADA_EN.plusHours(24)));

        assertThat(cuenta.enEspera(VERIFICADA_EN.plusHours(23).plusMinutes(59))).isTrue();
        assertThat(cuenta.enEspera(VERIFICADA_EN.plusHours(24))).isFalse();
    }

    @Test
    @DisplayName("correcto · una cuenta sin fecha de espera no espera")
    void sinFecha() {
        assertThat(cuenta(Optional.empty()).enEspera(VERIFICADA_EN)).isFalse();
    }
}
