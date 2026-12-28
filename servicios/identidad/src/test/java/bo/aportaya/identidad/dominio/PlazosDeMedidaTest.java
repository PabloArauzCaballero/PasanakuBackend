package bo.aportaya.identidad.dominio;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.identidad.dominio.PlazosDeMedida.Politica;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-134: el tiempo para defenderse se cuenta en dias habiles de Bolivia, venga en la hora que venga. */
class PlazosDeMedidaTest {

    private static final Politica CINCO = new Politica(5, 5, 12, 90);
    private static final Set<LocalDate> FERIADOS = Set.of(LocalDate.of(2026, 12, 25), LocalDate.of(2027, 1, 1));

    private static OffsetDateTime descargo(String desde, Set<LocalDate> feriados) {
        return PlazosDeMedida.limiteDescargo(OffsetDateTime.parse(desde), CINCO, PlazosDeMedida.calendario(feriados));
    }

    private static OffsetDateTime fin(String dia) {
        return OffsetDateTime.parse(dia + "T23:59:59-04:00");
    }

    @Test
    @DisplayName("una semana sin feriados: de viernes a viernes, sin contar sabado ni domingo")
    void semanaComun() {
        assertThat(descargo("2026-07-10T10:00:00-04:00", Set.of())).isAtSameInstantAs(fin("2026-07-17"));
    }

    @Test
    @DisplayName("fin de anio: saltea los dos fines de semana y los dos feriados")
    void finDeAnio() {
        assertThat(descargo("2026-12-24T10:00:00-04:00", FERIADOS)).isAtSameInstantAs(fin("2027-01-04"));
    }

    @Test
    @DisplayName("a las 22 de Bolivia ya es otro dia en UTC: el plazo es el mismo en las dos escrituras")
    void bordeDelDia() {
        assertThat(descargo("2026-07-10T22:00:00-04:00", Set.of())).isAtSameInstantAs(fin("2026-07-17"));
        assertThat(descargo("2026-07-11T02:00:00Z", Set.of())).isAtSameInstantAs(fin("2026-07-17"));
    }

    @Test
    @DisplayName("la apelacion y su resolucion se cuentan igual que el descargo")
    void losTresPlazosIguales() {
        var desde = OffsetDateTime.parse("2026-07-11T02:00:00Z");
        var calendario = PlazosDeMedida.calendario(Set.of());
        assertThat(PlazosDeMedida.limiteApelacion(desde, CINCO, calendario)).isAtSameInstantAs(fin("2026-07-17"));
        assertThat(PlazosDeMedida.limiteResolucionApelacion(desde, 5, calendario))
                .isAtSameInstantAs(fin("2026-07-17"));
    }

    @Test
    @DisplayName("un correo aceptado el viernes vale desde el lunes")
    void correoDelViernes() {
        assertThat(PlazosDeMedida.valeElCorreoDesde(
                        OffsetDateTime.parse("2026-07-10T18:00:00-04:00"), PlazosDeMedida.calendario(Set.of())))
                .isAtSameInstantAs(OffsetDateTime.parse("2026-07-13T00:00:00-04:00"));
    }
}
