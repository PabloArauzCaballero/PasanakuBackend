package bo.aportaya.conversaciones;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.conversaciones.dominio.soporte.HorarioDeAtencion;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** ADR-075 §6 · el tiempo de atencion. Lunes a viernes de 08:30 a 18:30 en La Paz; el feriado es SINTETICO. */
class HorarioDeAtencionTest {

    private static final LocalDate FERIADO = LocalDate.of(2027, 3, 10); // miercoles
    private static final HorarioDeAtencion HORARIO = new HorarioDeAtencion(
            Set.of(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY),
            LocalTime.of(8, 30),
            LocalTime.of(18, 30),
            ZoneId.of("America/La_Paz"),
            dia -> dia.equals(FERIADO));

    @ParameterizedTest(name = "{0} + {1} = {2}")
    @CsvSource({
        "2027-03-08T09:00-04:00, PT2H, 2027-03-08T11:00-04:00", // dentro del dia
        "2027-03-08T16:30-04:00, PT2H, 2027-03-08T18:30-04:00", // justo hasta el cierre
        "2027-03-08T17:30-04:00, PT2H, 2027-03-09T09:30-04:00", // cruza la noche
        "2027-03-08T23:00-04:00, PT1H, 2027-03-09T09:30-04:00", // abierto de noche
        "2027-03-08T06:00-04:00, PT1H, 2027-03-08T09:30-04:00", // antes de abrir
        "2027-03-09T17:30-04:00, PT2H, 2027-03-11T09:30-04:00", // cruza el feriado
        "2027-03-12T18:00-04:00, PT1H, 2027-03-15T09:00-04:00", // cruza el fin de semana
        "2027-03-13T12:00-04:00, PT10H, 2027-03-15T18:30-04:00" // abierto un sabado
    })
    void suma(OffsetDateTime inicio, Duration plazo, OffsetDateTime esperado) {
        assertThat(HORARIO.sumar(inicio, plazo)).isAtSameInstantAs(esperado);
        assertThat(HORARIO.entre(inicio, esperado)).isEqualTo(plazo);
        // La vuelta: cae en el mismo instante, o en el cierre anterior si empezo con la puerta cerrada.
        var vuelta = HORARIO.restar(esperado, plazo);
        assertThat(HORARIO.sumar(vuelta, plazo)).isAtSameInstantAs(esperado);
        assertThat(HORARIO.entre(vuelta, inicio)).isZero();
    }

    @Test
    @DisplayName("restar hasta la apertura cae en el cierre anterior: ida y vuelta da el mismo momento")
    void restarHastaLaApertura() {
        var cierre = OffsetDateTime.parse("2027-03-12T18:30-04:00"); // viernes
        assertThat(HORARIO.restar(HORARIO.sumar(cierre, Duration.ofHours(10)), Duration.ofHours(10)))
                .isAtSameInstantAs(cierre);
    }

    @Test
    @DisplayName("entre dos momentos al reves o fuera de horario no hay tiempo de atencion")
    void sinTiempo() {
        var lunes = OffsetDateTime.parse("2027-03-08T10:00-04:00");
        assertThat(HORARIO.entre(lunes, lunes.minusHours(1))).isZero();
        assertThat(HORARIO.entre(lunes.withHour(20), lunes.withHour(23))).isZero();
    }

    @Test
    @DisplayName("abierto: el inicio cuenta, el cierre no, y el feriado tampoco")
    void abierto() {
        assertThat(HORARIO.abiertoEn(OffsetDateTime.parse("2027-03-08T08:30-04:00")))
                .isTrue();
        assertThat(HORARIO.abiertoEn(OffsetDateTime.parse("2027-03-08T18:30-04:00")))
                .isFalse();
        assertThat(HORARIO.abiertoEn(OffsetDateTime.parse("2027-03-10T10:00-04:00")))
                .isFalse();
    }

    @Test
    @DisplayName("un horario sin dias o que cierra antes de abrir no se acepta")
    void invalido() {
        var zona = ZoneId.of("America/La_Paz");
        assertThatThrownBy(() -> new HorarioDeAtencion(Set.of(), LocalTime.MIN, LocalTime.NOON, zona, d -> false))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new HorarioDeAtencion(
                        Set.of(DayOfWeek.MONDAY), LocalTime.NOON, LocalTime.NOON, zona, d -> false))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
