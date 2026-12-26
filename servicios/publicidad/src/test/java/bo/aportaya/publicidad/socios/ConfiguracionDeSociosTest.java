package bo.aportaya.publicidad.socios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

import bo.aportaya.publicidad.socios.aplicacion.ConfiguracionDeSocios;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

/** El nivel de identidad que se le pide al representante: uno que kyc no otorga avisa al arrancar, sin impedirlo. */
@ExtendWith(OutputCaptureExtension.class)
class ConfiguracionDeSociosTest {

    @Test
    @DisplayName(
            "un nivel que ningun proceso otorga arranca y avisa; el que kyc otorga no avisa; uno desconocido no arranca")
    void nivelInalcanzable(CapturedOutput salida) {
        assertThat(con("BASICO").kycAlcanza("BASICO")).isTrue();
        assertThat(salida).doesNotContain("SOCIOS_KYB_NIVEL_KYC_MINIMO");
        assertThat(con("INTERMEDIO").kycAlcanza("BASICO")).isFalse();
        assertThat(salida).contains("SOCIOS_KYB_NIVEL_KYC_MINIMO pide INTERMEDIO y kyc otorga hasta BASICO");
        assertThatIllegalStateException().isThrownBy(() -> con("ALTO"));
    }

    private static ConfiguracionDeSocios con(String nivel) {
        return new ConfiguracionDeSocios(List.of("NIT"), nivel, new BigDecimal("20"), true);
    }
}
