package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.identidad.dominio.puertos.CodigoPorWhatsApp;
import bo.aportaya.identidad.infraestructura.adaptadores.whatsapp.ConfiguracionDeWhatsApp;
import bo.aportaya.plataforma.web.clientes.ConfiguracionDeCircuito;
import java.time.Duration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** ADR-100: el interruptor encendido a medias no arranca. */
class ConfiguracionDeWhatsAppTest {

    private CodigoPorWhatsApp configurar(boolean habilitado, String url, String clave, Duration espera) {
        return new ConfiguracionDeWhatsApp()
                .codigoPorWhatsApp(habilitado, url, clave, espera, ConfiguracionDeCircuito.porOmision());
    }

    @Test
    @DisplayName("Dado el interruptor apagado · Cuando arranca sin URL ni clave · Entonces WhatsApp queda apagado")
    void apagado() {
        assertThat(configurar(false, "", "", Duration.ofSeconds(10)).habilitado())
                .isFalse();
    }

    @ParameterizedTest(name = "url «{0}», clave «{1}», espera {2}")
    @CsvSource({
        "'', clave, PT10S",
        "http://whatsapp:3000, '', PT10S",
        "'  ', clave, PT10S",
        "whatsapp:3000, clave, PT10S",
        "ftp://whatsapp, clave, PT10S",
        "http://whatsapp:3000, clave, PT0S"
    })
    @DisplayName("Dado el interruptor encendido · Cuando falta o esta mal un dato · Entonces no arranca")
    void aMedias(String url, String clave, Duration espera) {
        assertThatThrownBy(() -> configurar(true, url, clave, espera)).isInstanceOf(IllegalStateException.class);
    }
}
