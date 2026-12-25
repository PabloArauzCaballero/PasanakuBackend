package bo.aportaya.plataforma.mensajeria;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.dominio.PeriodoDeTablero;
import java.util.List;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** ADR-098 · contar personas distintas, contra PostgreSQL real. Los hechos son sinteticos y van en la misma consulta. */
class PersonasDetrasRepositorioTest extends BaseDePruebaMensajeria {

    /** a, b y c el dia 1; a y b el 2; a cinco veces el 3; d y e en octubre. */
    private static final String HECHOS =
            """
            SELECT dia::date, md5(quien)::uuid
              FROM (VALUES ('2026-09-01','a'), ('2026-09-01','b'), ('2026-09-01','c'),
                           ('2026-09-02','a'), ('2026-09-02','b'),
                           ('2026-09-03','a'), ('2026-09-03','a'), ('2026-09-03','a'), ('2026-09-03','a'), ('2026-09-03','a'),
                           ('2026-10-01','d'), ('2026-10-02','e')) AS h (dia, quien)
             WHERE dia LIKE ?
            """;

    private PersonasDetras contar(String periodo, int minimo) {
        return PersonasDetras.contar(dsl, PeriodoDeTablero.de(periodo), minimo, DSL.resultQuery(HECHOS, periodo + "%"));
    }

    @Test
    @DisplayName("correcto: cuenta personas y no operaciones, y dice qué días no llegan y cuántas hay en todos juntos")
    void mes() {
        // El 2 (a, b) y el 3 (a) quedan ocultos: juntos son dos personas, no tres.
        assertThat(contar("2026-09", 3))
                .isEqualTo(new PersonasDetras(3, List.of("2026-09-02", "2026-09-03"), 2, false, false));
    }

    @Test
    @DisplayName("límite: un año se parte en meses; un día no tiene partes; justo el mínimo no se oculta")
    void anioYDia() {
        assertThat(contar("2026", 3)).isEqualTo(new PersonasDetras(5, List.of("2026-10"), 2, false, false));
        assertThat(contar("2026-09-03", 3)).isEqualTo(new PersonasDetras(1, List.of(), 0, false, false));
        assertThat(contar("2026-09", 1)).isEqualTo(new PersonasDetras(3, List.of(), 0, false, false));
    }

    @Test
    @DisplayName("inválido: sin hechos, o con una operación sin dueño conocido, no inventa personas")
    void vacio() {
        assertThat(contar("2001", 5)).isEqualTo(new PersonasDetras(0, List.of(), 0, false, false));
        assertThat(PersonasDetras.contar(
                        dsl,
                        PeriodoDeTablero.de("2026-09"),
                        5,
                        DSL.resultQuery("SELECT DATE '2026-09-01', NULL::uuid")))
                .isEqualTo(new PersonasDetras(0, List.of(), 0, false, false));
    }

    @Test
    @DisplayName("saldo: vale el menor entre quienes lo movieron y quienes lo tienen")
    void saldo() {
        assertThat(PersonasDetras.deSaldo(contar("2026-09", 3), 1).total()).isEqualTo(1);
        assertThat(PersonasDetras.deSaldo(contar("2026-09", 3), 90))
                .isEqualTo(new PersonasDetras(3, List.of("2026-09-02", "2026-09-03"), 2, true, false));
    }

    @Test
    @DisplayName("razón: vale el menor de sus componentes, no la unión")
    void razon() {
        var muchos = PersonasDetras.deSaldo(contar("2026", 1), 90);
        var uno = PersonasDetras.deSaldo(contar("2026-09-03", 1), 90);

        assertThat(PersonasDetras.deRazon(muchos, uno)).isEqualTo(new PersonasDetras(1, List.of(), 0, true, true));
    }
}
