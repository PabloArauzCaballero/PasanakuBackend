package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.aportes.trabajos.RecargosDeMoraDiarios;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.util.stream.StreamSupport;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * Condicion 147 · Lo que cobra de verdad el trabajo diario con la politica SEMBRADA, no con una de la prueba: 2.00 es 2 %. Si
 * alguien la siembra como fraccion o como 200, el importe cambia y se ve aca. Los dias de gracia no salen de esta politica: son
 * del grupo, y llegan ya sumados en {@code fecha_fin_gracia}.
 */
class CU21RecargoSembradoTest extends BaseDeAportes {

    private static final Path SEMILLA = Path.of("../../infra/seeders/minimos/02-politicas.json");

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    @ParameterizedTest(name = "cuota {0}, {1} dias de atraso: recargo {2}")
    @DisplayName("cuadre: con la política sembrada el recargo es el 2 % de la cuota, una vez y con tope")
    @CsvSource({"500.00, 10, 10.00", "2000.00, 30, 40.00", "8000.00, 10, 100.00", "500.00, 0, 0"})
    void conLaPoliticaSembrada(String cuota, int diasDeAtraso, BigDecimal esperado) throws Exception {
        JsonNode politica = politicaSembrada();
        var obligacion = fixtura.obligacion(fixtura.usuario(), cuota, -diasDeAtraso);
        fixtura.politicaDeMora(
                obligacion.grupoId(),
                politica.get("dias_gracia").asInt(),
                politica.get("tipo_recargo").asText(),
                politica.get("valor_recargo").asText(),
                politica.get("tope_recargo").asText());

        transaccion.executeWithoutResult(t -> new RecargosDeMoraDiarios(cobroCU).correr());

        BigDecimal cobrado = dsl.fetchValue(
                                """
                        SELECT COALESCE(SUM(monto_esperado), 0) FROM aportes.obligacion_aporte
                         WHERE tipo = 'RECARGO_MORA' AND obligacion_origen_id = ?
                        """,
                                obligacion.id())
                        instanceof BigDecimal b
                ? b
                : null;
        assertThat(cobrado).isEqualByComparingTo(esperado);
    }

    private static JsonNode politicaSembrada() throws Exception {
        JsonNode bloques = new ObjectMapper().readTree(SEMILLA.toFile()).get("bloques");
        return StreamSupport.stream(bloques.spliterator(), false)
                .filter(b -> "politica_mora".equals(b.path("tabla").asText()))
                .findFirst()
                .orElseThrow()
                .get("filas")
                .get(0);
    }
}
