package bo.aportaya.notificaciones.infraestructura.clientes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.URI;
import java.time.Duration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Regla 90.3.4 · la cuenta de servicio es opcional solo mientras las consultas estan apagadas. */
class ConfiguracionDeConsultasTest {

    private static final URI IDENTIDAD = URI.create("http://identidad.invalid");

    private final ConfiguracionDeConsultas configuracion = new ConfiguracionDeConsultas();

    @ParameterizedTest
    @CsvSource({"'','',''", "+59170000000,'',JBSWY3DPEHPK3PXP", "'',clave,JBSWY3DPEHPK3PXP", "+59170000000,clave,''"})
    @DisplayName("invalido: encendidas y con la cuenta incompleta, el servicio no arranca y dice que falta")
    void incompletaNoArranca(String telefono, String clave, String semilla) {
        assertThatThrownBy(() ->
                        configuracion.credencialDeServicio(IDENTIDAD, Duration.ofSeconds(1), telefono, clave, semilla))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("NOTIFICACIONES_SERVICIO_CLAVE");
    }

    @Test
    @DisplayName("limite: apagadas no hay credencial, y con la cuenta completa si")
    void apagadasSinCredencial() {
        assertThat(configuracion.sinCredencialDeServicio().vigente()).isEmpty();
        assertThat(configuracion.credencialDeServicio(
                        IDENTIDAD, Duration.ofSeconds(1), "+59170000000", "clave", "JBSWY3DPEHPK3PXP"))
                .isNotNull();
    }
}
