package bo.aportaya.plataforma.pruebas;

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

    /** Una fila de comun.registro_acceso_datos con ids y hora FIJOS que traen los digitos: el rojo de CU17ListadoTest. */
    private static final String RASTRO =
            "{\"id\":\"8b87777d-4000-4000-8000-000000000001\",\"tipo_dato\":\"HISTORIAL_PAGOS\","
                    + "\"justificacion\":\"CU-17 listado\",\"ticket_soporte_id\":null,\"cantidad_registros\":1,"
                    + "\"ip_origen\":\"10.0.0.17\",\"fecha_hora\":\"2026-12-25T04:10:10.007771+00:00\"}";

    @Test
    @DisplayName("limite: una fila de rastro cuyo UUID y cuya hora traen 777 y 10.00 no tiene ningun importe")
    void toleraElUuidYLaHora() {
        assertThatThrownBy(() -> assertThat(RASTRO).doesNotContain("777")).isInstanceOf(AssertionError.class);
        assertThatThrownBy(() -> assertThat(IdsAleatorios.neutralizados(RASTRO)).doesNotContain("777"))
                .as("sin el UUID todavia queda la hora")
                .isInstanceOf(AssertionError.class);

        assertThat(IdsAleatorios.sinIdsNiInstantes(RASTRO))
                .doesNotContain("777", "10.00")
                .contains("\"id\":\"<id>\"", "\"fecha_hora\":\"<instante>\"", "10.0.0.17");
    }

    @Test
    @DisplayName("rechaza el importe filtrado en cualquier campo de la fila que no sea identificador ni hora")
    void detectaElImporteEnCadaCampo() {
        for (String filtrado : List.of(
                RASTRO.replace("HISTORIAL_PAGOS", "PAGOS_777"),
                RASTRO.replace("CU-17 listado", "CU-17 bloqueo de Bs 777.00"),
                RASTRO.replace("CU-17 listado", "CU-17 del 2026-12-25 por 777"),
                RASTRO.replace("null", "\"T-777\""),
                RASTRO.replace("registros\":1", "registros\":777"),
                RASTRO.replace("}", ",\"monto\":77700}"))) {
            assertThat(filtrado).isNotEqualTo(RASTRO);
            assertThatThrownBy(() -> assertThat(IdsAleatorios.sinIdsNiInstantes(filtrado))
                            .doesNotContain("777"))
                    .as(filtrado)
                    .isInstanceOf(AssertionError.class);
        }
    }
}
