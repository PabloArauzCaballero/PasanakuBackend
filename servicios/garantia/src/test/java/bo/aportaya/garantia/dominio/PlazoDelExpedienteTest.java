package bo.aportaya.garantia.dominio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.CalendarioHabil;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** El plazo para defenderse, en dias habiles y hora de La Paz. El feriado es sintetico: lo pone la prueba. */
class PlazoDelExpedienteTest {

    private static final LocalDate FERIADO = LocalDate.of(2026, 12, 30);
    private static final CalendarioHabil CALENDARIO =
            d -> d.getDayOfWeek() == DayOfWeek.SATURDAY || d.getDayOfWeek() == DayOfWeek.SUNDAY || d.equals(FERIADO);

    private static OffsetDateTime limite(String desde, int dias) {
        return PlazoDelExpediente.limite(OffsetDateTime.parse(desde), dias, CALENDARIO);
    }

    @Test
    @DisplayName("correcto · cinco dias habiles desde un lunes saltan el feriado y el fin de semana")
    void correcto() {
        assertThat(limite("2026-12-28T14:00:00Z", 5)).isEqualTo(OffsetDateTime.parse("2027-01-06T03:59:59Z"));
    }

    @Test
    @DisplayName("limite · de noche en La Paz todavia es el dia anterior al de UTC: ese es el que no cuenta")
    void deNoche() {
        assertThat(limite("2026-12-29T03:59:59Z", 1)).isEqualTo(OffsetDateTime.parse("2026-12-30T03:59:59Z"));
        assertThat(limite("2026-12-29T04:00:00Z", 1)).isEqualTo(OffsetDateTime.parse("2027-01-01T03:59:59Z"));
    }

    @Test
    @DisplayName("invalido · un plazo de cero dias no es un plazo")
    void sinDias() {
        assertThatThrownBy(() -> limite("2026-12-28T14:00:00Z", 0)).isInstanceOf(IllegalArgumentException.class);
    }
}
