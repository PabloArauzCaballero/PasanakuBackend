package bo.aportaya.identidad.dominio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.identidad.dominio.PlazosDeMedida.Politica;
import bo.aportaya.plataforma.dominio.CalendarioHabil;
import bo.aportaya.plataforma.dominio.ErrorDeDominio;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** CU-134: el tiempo para defenderse son dias habiles de Bolivia y termina al cierre del dia de La Paz, no del dia UTC. */
class PlazosDeMedidaTest {

    private static final Politica CINCO_DIAS = new Politica(5, 5, 12, 90);
    private static final CalendarioHabil CALENDARIO =
            PlazosDeMedida.calendario(Set.of(LocalDate.of(2026, 12, 25), LocalDate.of(2027, 1, 1)), Set.of(2026, 2027));

    @ParameterizedTest(name = "corre desde {0} y termina {1}")
    @CsvSource({
        // Una semana comun: de viernes a viernes, tambien de noche, cuando en UTC ya es sabado.
        "2026-07-10T10:00:00-04:00, 2026-07-17T23:59:59-04:00",
        "2026-07-10T22:00:00-04:00, 2026-07-17T23:59:59-04:00",
        // Fin de anio: avisada el jueves 24, con los feriados del 25 y del 1 y dos fines de semana en el medio.
        "2026-12-24T10:00:00-04:00, 2027-01-04T23:59:59-04:00",
        // Avisada un sabado: empieza el lunes.
        "2026-07-11T10:00:00-04:00, 2026-07-17T23:59:59-04:00",
        // Los dos bordes de la medianoche de La Paz.
        "2026-12-14T23:59:59-04:00, 2026-12-21T23:59:59-04:00",
        "2026-12-15T00:00:00-04:00, 2026-12-22T23:59:59-04:00",
    })
    @DisplayName("descargo, apelacion y resolucion se cuentan igual, venga el momento en la zona que venga")
    void cincoDiasHabiles(OffsetDateTime desde, OffsetDateTime esperado) {
        for (var zona : new ZoneOffset[] {ZoneOffset.ofHours(-4), ZoneOffset.UTC, ZoneOffset.ofHours(9)}) {
            var momento = desde.withOffsetSameInstant(zona);
            assertThat(PlazosDeMedida.limiteDescargo(momento, CINCO_DIAS, CALENDARIO))
                    .isAtSameInstantAs(esperado);
            assertThat(PlazosDeMedida.limiteApelacion(momento, CINCO_DIAS, CALENDARIO))
                    .isAtSameInstantAs(esperado);
            assertThat(PlazosDeMedida.limiteResolucionApelacion(momento, 5, CALENDARIO))
                    .isAtSameInstantAs(esperado);
        }
    }

    @Test
    @DisplayName("un correo aceptado el viernes vale desde el lunes")
    void correoDelViernes() {
        assertThat(PlazosDeMedida.valeElCorreoDesde(OffsetDateTime.parse("2026-07-10T18:00:00-04:00"), CALENDARIO))
                .isAtSameInstantAs(OffsetDateTime.parse("2026-07-13T00:00:00-04:00"));
    }

    @Test
    @DisplayName("si el plazo llega a un anio sin feriados cargados no se calcula, y dice cual falta")
    void faltanLosFeriados() {
        var solo2026 = PlazosDeMedida.calendario(Set.of(LocalDate.of(2026, 12, 25)), Set.of(2026));
        assertThatThrownBy(() -> PlazosDeMedida.limiteDescargo(
                        OffsetDateTime.parse("2026-12-24T10:00:00-04:00"), CINCO_DIAS, solo2026))
                .isInstanceOf(ErrorDeDominio.class)
                .hasMessageContaining("2027");
        assertThat(PlazosDeMedida.limiteDescargo(
                        OffsetDateTime.parse("2026-07-10T10:00:00-04:00"), CINCO_DIAS, solo2026))
                .isAtSameInstantAs(OffsetDateTime.parse("2026-07-17T23:59:59-04:00"));
    }
}
