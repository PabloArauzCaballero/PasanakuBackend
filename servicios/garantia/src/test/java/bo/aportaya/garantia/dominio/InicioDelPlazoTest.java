package bo.aportaya.garantia.dominio;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class InicioDelPlazoTest {

    private static final OffsetDateTime HECHO = OffsetDateTime.of(2026, 12, 1, 10, 0, 0, 0, ZoneOffset.UTC);
    private static final OffsetDateTime AHORA = HECHO.plusDays(10);

    @Test
    @DisplayName("correcto · vale la mas tardia: un mensaje que llega diez dias tarde no descuenta dias")
    void laMasTardia() {
        assertThat(InicioDelPlazo.desde(HECHO.plusHours(1), HECHO, AHORA)).contains(AHORA);
    }

    @Test
    @DisplayName("limite · un minuto de diferencia entre relojes se admite a los dos lados")
    void tolerancia() {
        assertThat(InicioDelPlazo.desde(HECHO.minusMinutes(1), HECHO, AHORA)).contains(AHORA);
        assertThat(InicioDelPlazo.desde(AHORA.plusMinutes(1), HECHO, AHORA)).contains(AHORA.plusMinutes(1));
    }

    @Test
    @DisplayName("invalido · antes del hecho o en el futuro no cuenta")
    void imposibles() {
        assertThat(InicioDelPlazo.desde(HECHO.minusSeconds(61), HECHO, AHORA)).isEmpty();
        assertThat(InicioDelPlazo.desde(AHORA.plusSeconds(61), HECHO, AHORA)).isEmpty();
    }
}
