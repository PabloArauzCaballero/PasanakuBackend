package bo.aportaya.garantia.dominio;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.dominio.CalendarioHabil;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class PrimerDiaSinAvisoTest {

    /** Viernes 1 de enero de 2027, feriado; los fines de semana los descarta el calendario de la plataforma. */
    private static final CalendarioHabil CON_FERIADO = fecha ->
            fecha.equals(LocalDate.of(2027, 1, 1)) || fecha.getDayOfWeek().getValue() > 5;

    private static boolean yaSeMuestra(String abierto, String ahora) {
        return OffsetDateTime.parse(abierto)
                .isBefore(PrimerDiaSinAviso.abiertosAntesDe(OffsetDateTime.parse(ahora), CON_FERIADO));
    }

    @Test
    @DisplayName("correcto · abierto el lunes, aparece al terminar el martes")
    void entreSemana() {
        assertThat(yaSeMuestra("2026-12-28T10:00:00-04:00", "2026-12-29T23:00:00-04:00"))
                .isFalse();
        assertThat(yaSeMuestra("2026-12-28T10:00:00-04:00", "2026-12-30T00:00:00-04:00"))
                .isTrue();
    }

    @Test
    @DisplayName("limite · feriado y fin de semana no cuentan: abierto el jueves 31, aparece al terminar el lunes 4")
    void conFeriado() {
        assertThat(yaSeMuestra("2026-12-31T23:59:59-04:00", "2027-01-04T23:59:00-04:00"))
                .isFalse();
        assertThat(yaSeMuestra("2026-12-31T23:59:59-04:00", "2027-01-05T00:00:01-04:00"))
                .isTrue();
    }

    @Test
    @DisplayName("invalido · lo recien abierto no se muestra, aunque sea fin de semana")
    void recienAbierto() {
        assertThat(yaSeMuestra("2027-01-02T10:00:00-04:00", "2027-01-03T10:00:00-04:00"))
                .isFalse();
    }
}
