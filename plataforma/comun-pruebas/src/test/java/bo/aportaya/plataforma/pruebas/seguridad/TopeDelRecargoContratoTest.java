package bo.aportaya.plataforma.pruebas.seguridad;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * R-GRP-24 · el maximo del tope del recargo por mora esta escrito en seis lugares: no hay de donde leerlo en comun entre la base,
 * los servicios y la app. Aca se leen todos: el que cambie solo, falla. Para cambiarlo, se cambian los seis y {@link #MAXIMO}.
 */
class TopeDelRecargoContratoTest {

    private static final BigDecimal MAXIMO = new BigDecimal("100.00");

    @ParameterizedTest(name = "{0}: {1}")
    @DisplayName("el maximo del tope del recargo es el mismo en la base, los servicios, la app y el diagnostico")
    @CsvSource(
            delimiter = '|',
            value = {
                "grupos | servicios/grupos/src/main/resources/application.yml | tope-recargo-mora-maximo: \"([\\d.]+)\"",
                "aportes | servicios/aportes/src/main/resources/application.yml | tope-recargo-mora-maximo: \"([\\d.]+)\"",
                "tope del grupo | sql/40_reglas/restricciones.sql | tope_recargo_mora <= ([\\d.]+)",
                "tope de la politica | sql/40_reglas/restricciones.sql"
                        + " | ck_politica_mora_tope_maximo CHECK \\(tope_recargo > 0 AND tope_recargo <= ([\\d.]+)\\)",
                "app | apps/movil/lib/pantallas/pasanaku/tope_del_recargo.dart | topeMaximoDelRecargo = '([\\d.]+)'",
                "diagnostico | despliegue/diagnosticos/topes_de_recargo_fuera_del_maximo.sql | tope_recargo > ([\\d.]+)",
            })
    void elMismoMaximo(String lugar, String archivo, String patron) throws IOException {
        String texto = Files.readString(ReglasDeAlarma.RAIZ.resolve(archivo));
        var encontrados = Pattern.compile(patron)
                .matcher(texto)
                .results()
                .map(m -> new BigDecimal(m.group(1)))
                .toList();
        assertThat(encontrados)
                .as("%s: en %s hay exactamente uno, y es %s", lugar, archivo, MAXIMO)
                .hasSize(1)
                .allSatisfy(valor -> assertThat(valor).isEqualByComparingTo(MAXIMO));
    }
}
