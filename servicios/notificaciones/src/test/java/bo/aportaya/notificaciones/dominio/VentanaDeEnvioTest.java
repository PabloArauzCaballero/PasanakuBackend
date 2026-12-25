package bo.aportaya.notificaciones.dominio;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalTime;
import java.time.OffsetDateTime;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** La franja es hora de Bolivia (UTC-4), aunque CU-80 le pase el instante en UTC. */
class VentanaDeEnvioTest {

    private final VentanaDeEnvio ventana = new VentanaDeEnvio(LocalTime.of(8, 0), LocalTime.of(21, 0));

    @ParameterizedTest(name = "{0} sale ahora")
    @DisplayName("Dentro de la franja de La Paz sale, incluidos los bordes")
    @CsvSource({"2026-12-25T12:00:00Z", "2026-12-25T18:30:00Z", "2026-12-26T00:59:59Z"})
    void dentro(OffsetDateTime instante) {
        assertThat(ventana.decidir(instante, false).ahora()).isTrue();
    }

    @ParameterizedTest(name = "{0} se reprograma para {1}")
    @DisplayName("Fuera de la franja de La Paz espera a la proxima apertura, y no a la de UTC")
    @CsvSource({
        // 04:00 en La Paz: con la hora de UTC sin convertir, salia.
        "2026-12-25T08:00:00Z, 2026-12-25T12:00:00Z",
        "2026-12-25T11:59:59Z, 2026-12-25T12:00:00Z",
        // 21:00 en La Paz del 25, que en UTC ya es 26: espera al 26 en La Paz.
        "2026-12-26T01:00:00Z, 2026-12-26T12:00:00Z",
    })
    void fuera(OffsetDateTime instante, OffsetDateTime apertura) {
        var decision = ventana.decidir(instante, false);
        assertThat(decision.ahora()).isFalse();
        assertThat(decision.reprogramadaPara().toInstant()).isEqualTo(apertura.toInstant());
        assertThat(ventana.decidir(instante, true).ahora()).isTrue();
    }
}
