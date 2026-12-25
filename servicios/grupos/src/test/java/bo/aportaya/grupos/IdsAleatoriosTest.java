package bo.aportaya.grupos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** La causa del rojo al azar de CU137DesempateSorteadoTest, reproducida con un digest FIJO. */
class IdsAleatoriosTest {

    /** El paquete tal como se publica: "snapshot:" + 64 hex, con un digest que trae "512", y el orden. */
    private static final String PUBLICADO = "snapshot:" + "0f3a5129".repeat(8) + "[3, 1, 4, 2]";

    @Test
    @DisplayName("la asercion vieja (doesNotContain crudo) falla con un digest que trae los digitos, sin puntaje")
    void laViejaDaFalsoPositivo() {
        assertThatThrownBy(() -> assertThat(PUBLICADO).doesNotContain("512")).isInstanceOf(AssertionError.class);
    }

    @Test
    @DisplayName("la asercion nueva tolera el digest")
    void laNuevaToleraElDigest() {
        assertThat(IdsAleatorios.neutralizados(PUBLICADO)).doesNotContain("512");
    }

    @Test
    @DisplayName("la asercion nueva SI falla si el puntaje aparece, en cualquier forma que no sea un id")
    void laNuevaDetectaElPuntaje() {
        for (String filtrado : List.of(
                PUBLICADO.replace("[", "|puntaje:512.75["),
                PUBLICADO.replace("[", "|512.75["),
                PUBLICADO.replace("[", "|51275["),
                PUBLICADO.replace("[3,", "[512,"))) {
            assertThatThrownBy(() ->
                            assertThat(IdsAleatorios.neutralizados(filtrado)).doesNotContain("512"))
                    .as(filtrado)
                    .isInstanceOf(AssertionError.class);
        }
    }

    @Test
    @DisplayName("un UUID canonico tambien se neutraliza, y solo el")
    void neutralizaUnUuid() {
        assertThat(IdsAleatorios.neutralizados("{\"id\":\"a5120000-4000-4000-8512-000000000512\",\"n\":512}"))
                .isEqualTo("{\"id\":\"<id>\",\"n\":512}");
    }
}
