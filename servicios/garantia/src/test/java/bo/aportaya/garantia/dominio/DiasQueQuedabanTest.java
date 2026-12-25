package bo.aportaya.garantia.dominio;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.DayOfWeek;
import java.time.OffsetDateTime;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** R-GAR-22 · la pausa por suspension. El plazo del ejemplo vence el lunes 2026-12-28 a las 23:59:59 de La Paz. */
class DiasQueQuedabanTest {

    @ParameterizedTest(name = "{2}")
    @CsvSource({
        "2026-12-22T15:00:00Z, 5, el martes: quedan martes a viernes y el lunes",
        "2026-12-25T15:00:00Z, 2, el viernes: el fin de semana no cuenta",
        "2026-12-28T15:00:00Z, 1, el ultimo dia todavia es un dia",
        "2026-12-29T03:59:58Z, 1, el ultimo segundo del ultimo dia tambien",
        "2026-12-26T15:00:00Z, 1, un sabado: queda el lunes",
        "2026-12-01T15:00:00Z, 5, nunca mas que el plazo completo"
    })
    @DisplayName("limite · los dias habiles que quedaban, contando entero el de la pausa")
    void quedaban(String pausa, int dias, String porque) {
        assertThat(DiasQueQuedaban.de(
                        OffsetDateTime.parse(pausa),
                        OffsetDateTime.parse("2026-12-29T03:59:59Z"),
                        5,
                        f -> f.getDayOfWeek() == DayOfWeek.SATURDAY || f.getDayOfWeek() == DayOfWeek.SUNDAY))
                .as(porque)
                .isEqualTo(dias);
    }
}
