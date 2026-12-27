package bo.aportaya.notificaciones.dominio;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.notificaciones.dominio.campanas.PoliticaDeMarketing;
import java.time.Instant;
import java.time.LocalTime;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Cuando vence un aviso comercial: al empezar el proximo descanso, en hora de La Paz (UTC-4). */
class PoliticaDeMarketingTest {

    @ParameterizedTest(name = "desde las {0}, a las {1} vence {2}")
    @DisplayName("El vencimiento cae hoy, manana o justo en el borde, tambien con un descanso de siesta")
    @CsvSource({
        "20:00, 2026-12-25T13:00:00Z, 2026-12-26T00:00:00Z",
        "20:00, 2026-12-25T23:59:59Z, 2026-12-26T00:00:00Z",
        "20:00, 2026-12-26T00:00:00Z, 2026-12-27T00:00:00Z",
        "13:00, 2026-12-25T16:00:00Z, 2026-12-25T17:00:00Z",
        "13:00, 2026-12-25T18:30:00Z, 2026-12-26T17:00:00Z"
    })
    void vencimiento(LocalTime desde, Instant ahora, Instant vence) {
        var politica = new PoliticaDeMarketing(desde, desde.plusHours(2), 2, 7, false);
        assertThat(politica.proximoDescanso(ahora)).isEqualTo(vence);
    }
}
