package bo.aportaya.plataforma.mensajeria;

import static org.assertj.core.api.Assertions.assertThat;

import org.jooq.impl.DSL;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** ADR-098 · contar personas distintas, contra PostgreSQL real. Los hechos son sinteticos y van en la misma consulta. */
class PersonasDetrasRepositorioTest extends BaseDePruebaMensajeria {

    private PersonasDetras contar(String... quienes) {
        return PersonasDetras.contar(
                dsl, DSL.resultQuery("SELECT md5(q)::uuid FROM unnest(?::varchar[]) AS u (q)", (Object) quienes));
    }

    @Test
    @DisplayName("correcto: cinco operaciones de dos personas son dos")
    void personasYNoOperaciones() {
        assertThat(contar("a", "a", "a", "b", "b")).isEqualTo(new PersonasDetras(2, false));
    }

    @Test
    @DisplayName("límite: sin operaciones, o sin dueño conocido, no hay personas")
    void nadie() {
        assertThat(contar().total()).isZero();
        assertThat(contar("a", null, null).total()).isEqualTo(1);
    }

    @Test
    @DisplayName("una tasa vale por el menor de sus dos grupos: los que sí y los que no")
    void elMenor() {
        var muchos = new PersonasDetras(90, false);

        assertThat(contar("a").deUnSaldo()).isEqualTo(new PersonasDetras(1, true));
        assertThat(PersonasDetras.deTasa(contar("a", "b"), muchos)).isEqualTo(new PersonasDetras(2, false));
        // 88 de 90 dice tanto de los dos que faltan como 2 de 90.
        assertThat(PersonasDetras.deTasa(new PersonasDetras(88, false), muchos))
                .isEqualTo(new PersonasDetras(2, false));
    }
}
