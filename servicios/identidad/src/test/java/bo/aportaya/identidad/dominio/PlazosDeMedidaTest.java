package bo.aportaya.identidad.dominio;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.identidad.dominio.PlazosDeMedida.Politica;
import bo.aportaya.plataforma.dominio.CalendarioHabil;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** CU-134: los plazos de la persona terminan al final del dia de La Paz, no al final del dia UTC. */
class PlazosDeMedidaTest {

    private static final Politica CINCO_DIAS = new Politica(5, 5, 12, 90);
    // Sin feriados: solo el fin de semana es no habil.
    private static final CalendarioHabil SIN_FERIADOS =
            d -> d.getDayOfWeek() == DayOfWeek.SATURDAY || d.getDayOfWeek() == DayOfWeek.SUNDAY;

    @ParameterizedTest(name = "corre desde {0} y termina {1}")
    @CsvSource({
        // Lunes de dia, lunes de noche (en UTC ya es martes) y viernes de noche (en UTC ya es sabado).
        "2026-12-21T10:00:00-04:00, 2026-12-28T23:59:59-04:00",
        "2026-12-21T21:00:00-04:00, 2026-12-28T23:59:59-04:00",
        "2026-12-18T21:00:00-04:00, 2026-12-25T23:59:59-04:00",
        // Los dos bordes de la medianoche de La Paz.
        "2026-12-21T23:59:59-04:00, 2026-12-28T23:59:59-04:00",
        "2026-12-22T00:00:00-04:00, 2026-12-29T23:59:59-04:00",
    })
    @DisplayName(
            "descargo, apelacion y resolucion terminan a las 23:59:59 de La Paz, venga el momento en la zona que venga")
    void terminaALaMedianocheDeLaPaz(OffsetDateTime desde, OffsetDateTime esperado) {
        for (var zona : new ZoneOffset[] {ZoneOffset.ofHours(-4), ZoneOffset.UTC, ZoneOffset.ofHours(9)}) {
            var momento = desde.withOffsetSameInstant(zona);
            assertThat(PlazosDeMedida.limiteDescargo(momento, CINCO_DIAS, SIN_FERIADOS))
                    .isAtSameInstantAs(esperado);
            assertThat(PlazosDeMedida.limiteApelacion(momento, CINCO_DIAS, SIN_FERIADOS))
                    .isAtSameInstantAs(esperado);
            assertThat(PlazosDeMedida.limiteResolucionApelacion(momento, 5, SIN_FERIADOS))
                    .isAtSameInstantAs(esperado);
        }
    }

    @Test
    @DisplayName("un feriado en el medio corre el final un dia, siempre al cierre del dia de La Paz")
    void feriado() {
        var feriados = Set.of(LocalDate.of(2026, 12, 25));
        CalendarioHabil conNavidad = d -> SIN_FERIADOS.esNoHabil(d) || feriados.contains(d);
        assertThat(PlazosDeMedida.limiteApelacion(OffsetDateTime.parse("2026-12-22T01:00:00Z"), CINCO_DIAS, conNavidad))
                .isAtSameInstantAs(OffsetDateTime.parse("2026-12-29T23:59:59-04:00"));
    }
}
