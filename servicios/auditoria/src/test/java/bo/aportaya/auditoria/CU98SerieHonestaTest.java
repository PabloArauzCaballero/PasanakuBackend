package bo.aportaya.auditoria;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.auditoria.aplicacion.CU98PublicarTablero.Indicador;
import bo.aportaya.auditoria.aplicacion.CU98PublicarTablero.PuntoDeSerie;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-98 · la serie y la variacion no dicen mas, ni otra cosa, que el valor: mismo minimo de casos punto por punto, misma
 * granularidad y misma version de la definicion.
 */
class CU98SerieHonestaTest extends BaseDeAuditoria {

    @Test
    @DisplayName("Dado un mes anterior por debajo del mínimo · Cuando se publica el mes actual · Entonces ese punto no"
            + " sale en la serie ni se deja deducir por la variación")
    void elPuntoConPocosCasosNoSale() {
        UUID def = fixtura.definicion("SERIE_MINIMO_50", "RIESGO", "MENOR_ES_MEJOR", 5, "v1");
        fixtura.indicador(def, "SERIE_MINIMO_50", "2050-01", "70.0000", null, 40, false);
        fixtura.indicador(def, "SERIE_MINIMO_50", "2050-02", "88.0000", null, 3, false);
        fixtura.indicador(def, "SERIE_MINIMO_50", "2050-03", "91.0000", null, 40, false);

        Indicador marzo = unico("2050-03");

        assertThat(marzo.serie()).extracting(PuntoDeSerie::periodo).containsExactly("2050-01");
        assertThat(marzo.variacionPeriodoAnterior()).isEmpty();
    }

    @Test
    @DisplayName("Dado un indicador oculto · Cuando se publica · Entonces tampoco se dice cuántos casos eran")
    void losCasosDeUnOcultoNoSalen() {
        UUID def = fixtura.definicion("SERIE_CASOS_51", "RIESGO", "MENOR_ES_MEJOR", 5, "v1");
        fixtura.indicador(def, "SERIE_CASOS_51", "2051-01", "3.0000", null, 3, false);

        Indicador enero = unico("2051-01");

        assertThat(enero.suprimidoPorPrivacidad()).isTrue();
        assertThat(enero.casos()).isEmpty();
        assertThat(enero.minimoCasos()).isEqualTo(5);
    }

    @Test
    @DisplayName(
            "Dado un indicador con foto diaria y mensual · Cuando se publica el mes · Entonces la serie trae meses y"
                    + " la variación compara contra el mes anterior, no contra un día")
    void unMesNoSeComparaConUnDia() {
        UUID def = fixtura.definicion("SERIE_GRANO_52", "FINANZAS", "MAYOR_ES_MEJOR", 0, "v1");
        fixtura.indicador(def, "SERIE_GRANO_52", "2052-01", "100.0000", null, 40, false);
        fixtura.indicador(def, "SERIE_GRANO_52", "2052-01-31", "5.0000", null, 40, false);
        fixtura.indicador(def, "SERIE_GRANO_52", "2052-02", "150.0000", null, 40, false);

        Indicador febrero = unico("2052-02");

        assertThat(febrero.serie()).extracting(PuntoDeSerie::periodo).containsExactly("2052-01");
        assertThat(febrero.variacionPeriodoAnterior()).contains(new BigDecimal("50.00"));
    }

    @Test
    @DisplayName(
            "Dado un período anterior sin foto · Cuando se publica el actual · Entonces no hay variación: el valor de"
                    + " dos períodos atrás no es «el período anterior»")
    void unHuecoNoSeSalta() {
        UUID def = fixtura.definicion("SERIE_HUECO_53", "FINANZAS", "MAYOR_ES_MEJOR", 0, "v1");
        fixtura.indicador(def, "SERIE_HUECO_53", "2053-01", "100.0000", null, 40, false);
        fixtura.indicador(def, "SERIE_HUECO_53", "2053-03", "150.0000", null, 40, false);

        Indicador marzo = unico("2053-03");

        assertThat(marzo.serie()).extracting(PuntoDeSerie::periodo).containsExactly("2053-01");
        assertThat(marzo.variacionPeriodoAnterior()).isEmpty();
    }

    @Test
    @DisplayName(
            "Dado un cambio de fórmula · Cuando se publica el primer período con la nueva · Entonces no hay variación"
                    + " contra la vieja y cada punto dice su versión")
    void dosVersionesNoSeComparan() {
        UUID v1 = fixtura.definicion("SERIE_VERSION_54", "RIESGO", "MENOR_ES_MEJOR", 0, "v1");
        UUID v2 = fixtura.definicion("SERIE_VERSION_54", "RIESGO", "MENOR_ES_MEJOR", 0, "v2");
        fixtura.indicador(v1, "SERIE_VERSION_54", "2054-01", "5.0000", null, 40, false);
        fixtura.indicador(v2, "SERIE_VERSION_54", "2054-02", "3.0000", null, 40, false);

        Indicador febrero = unico("2054-02");

        assertThat(febrero.variacionPeriodoAnterior()).isEmpty();
        assertThat(febrero.serie())
                .extracting(PuntoDeSerie::periodo, PuntoDeSerie::definicionVersion)
                .containsExactly(org.assertj.core.groups.Tuple.tuple("2054-01", "v1"));
    }

    @Test
    @DisplayName(
            "Dado un período recalculado con la fórmula nueva · Cuando se pide la serie · Entonces sale un solo punto"
                    + " de ese período, el de la versión del valor publicado")
    void unPeriodoConDosVersionesDaUnPunto() {
        UUID v1 = fixtura.definicion("SERIE_RECALCULO_55", "RIESGO", "MENOR_ES_MEJOR", 0, "v1");
        UUID v2 = fixtura.definicion("SERIE_RECALCULO_55", "RIESGO", "MENOR_ES_MEJOR", 0, "v2");
        fixtura.indicador(v2, "SERIE_RECALCULO_55", "2055-01", "4.0000", null, 40, false);
        fixtura.indicador(v1, "SERIE_RECALCULO_55", "2055-01", "8.0000", null, 40, false);
        fixtura.indicador(v2, "SERIE_RECALCULO_55", "2055-02", "3.0000", null, 40, false);

        Indicador febrero = unico("2055-02");

        assertThat(febrero.serie())
                .extracting(PuntoDeSerie::valor, PuntoDeSerie::definicionVersion)
                .containsExactly(org.assertj.core.groups.Tuple.tuple(new BigDecimal("4.0000"), "v2"));
        assertThat(febrero.variacionPeriodoAnterior()).contains(new BigDecimal("-25.00"));
    }

    private static Indicador unico(String periodo) {
        var indicadores = tablero(periodo).indicadores();
        assertThat(indicadores).hasSize(1);
        return indicadores.get(0);
    }
}
