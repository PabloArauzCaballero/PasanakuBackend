package bo.aportaya.plataforma.web.clientes;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.context.annotation.Configuration;

/** El arranque real de Spring, con la variable en false: solo la respeta fuera de production y staging. */
class CuentaDeServicioObligatoriaEnProduccionTest {

    @Configuration
    static class Vacia {}

    private static String valorCon(String perfil) {
        var aplicacion = new SpringApplication(Vacia.class);
        aplicacion.setWebApplicationType(WebApplicationType.NONE);
        try (var contexto = aplicacion.run(
                "--spring.profiles.active=" + perfil, "--aportaya.servicios.credencial-obligatoria=false")) {
            return contexto.getEnvironment().getProperty("aportaya.servicios.credencial-obligatoria");
        }
    }

    @Test
    @DisplayName("en production y staging no se puede apagar")
    void productivo() {
        assertThat(valorCon("production")).isEqualTo("true");
        assertThat(valorCon("staging")).isEqualTo("true");
        assertThat(valorCon("local,production")).isEqualTo("true");
    }

    @Test
    @DisplayName("en local y test vale lo que diga la variable")
    void dePrueba() {
        assertThat(valorCon("local")).isEqualTo("false");
        assertThat(valorCon("test")).isEqualTo("false");
    }
}
