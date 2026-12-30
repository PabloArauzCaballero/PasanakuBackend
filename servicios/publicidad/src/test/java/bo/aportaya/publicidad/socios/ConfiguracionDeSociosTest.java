package bo.aportaya.publicidad.socios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

import bo.aportaya.publicidad.socios.aplicacion.ConfiguracionDeSocios;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** El nivel de identidad del representante es el mas alto del modelo (decision del dueno, 2026-12-30). */
class ConfiguracionDeSociosTest {

    @Test
    @DisplayName("solo COMPLETO alcanza: ni los niveles de abajo, ni uno desconocido, ni la falta de dato")
    void soloElNivelMasAlto() {
        var config = con("NIT");
        assertThat(config.kycAlcanza("COMPLETO")).isTrue();
        for (String nivel : new String[] {"INTERMEDIO", "BASICO", "NINGUNO", "AVANZADO", "", null}) {
            assertThat(config.kycAlcanza(nivel)).as(String.valueOf(nivel)).isFalse();
        }
        assertThatIllegalStateException().isThrownBy(() -> con("CARNET"));
    }

    private static ConfiguracionDeSocios con(String documento) {
        return new ConfiguracionDeSocios(List.of(documento), new BigDecimal("20"), true);
    }
}
