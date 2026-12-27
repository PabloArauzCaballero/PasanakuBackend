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

        assertThat(PersonasDetras.deTasa(contar("a", "b"), muchos)).isEqualTo(new PersonasDetras(2, false));
        // 88 de 90 dice tanto de los dos que faltan como 2 de 90.
        assertThat(PersonasDetras.deTasa(new PersonasDetras(88, false), muchos))
                .isEqualTo(new PersonasDetras(2, false));
    }

    /** «quien monto»; «-» es que no se sabe de quien es. */
    private PersonasDetras importes(String... aportes) {
        return PersonasDetras.deImportes(
                dsl,
                DSL.resultQuery(
                        """
                        SELECT CASE WHEN split_part(a, ' ', 1) <> '-' THEN md5(split_part(a, ' ', 1))::uuid END,
                               split_part(a, ' ', 2)::numeric
                          FROM unnest(?::varchar[]) AS u (a)
                        """,
                        (Object) aportes));
    }

    @Test
    @DisplayName("margen: lo de todos menos los dos mayores, sobre el mayor, sumando lo de cada persona")
    void margen() {
        // El ejemplo del manual europeo: el segundo resta sus 49 y sabe que el primero puso a lo sumo 51.
        assertThat(importes("a 50", "b 49", "c 1").margen()).isEqualByComparingTo("2");
        assertThat(importes("a 30", "b 49", "a 20", "c 1").margen()).isEqualByComparingTo("2");
        assertThat(importes("a 10", "b 10", "c 10", "d 10", "e 10").margen()).isEqualByComparingTo("300");
        assertThat(importes("a 900", "b 1", "c 1", "d 1", "e 1").margen()).isEqualByComparingTo("0.33");
    }

    @Test
    @DisplayName(
            "margen, límites: sin nadie no hay; con uno o dos es cero; lo que no se sabe de quién es cuenta como de uno")
    void margenEnLosBordes() {
        assertThat(importes()).isEqualTo(new PersonasDetras(0, false, null));
        assertThat(importes("a 5").margen()).isEqualByComparingTo("0");
        assertThat(importes("a 5", "b 5").margen()).isEqualByComparingTo("0");
        var sinDuenio = importes("a 1", "b 1", "c 1", "- 50", "- 50");
        assertThat(sinDuenio.total()).isEqualTo(3);
        assertThat(sinDuenio.margen()).isEqualByComparingTo("2");
    }

    @Test
    @DisplayName("saldo: cuentan los que entraron, con el margen más chico de los que entraron y los que están")
    void deUnSaldo() {
        var entraron = importes("a 10", "b 10", "c 10");
        var estan = importes("a 10", "b 10", "c 10", "z 900");

        assertThat(PersonasDetras.deUnSaldo(entraron, estan))
                .isEqualTo(new PersonasDetras(3, true, new java.math.BigDecimal("2.22")));
    }
}
