package bo.aportaya.plataforma.web.clientes;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.context.annotation.Configuration;

/** El arranque real de Spring, con la variable en false: solo la respeta en local y test. */
class CuentaDeServicioObligatoriaEnProduccionTest {

    @Configuration
    static class Vacia {}

    private static String valorCon(String perfil, String... mas) {
        var aplicacion = new SpringApplication(Vacia.class);
        aplicacion.setWebApplicationType(WebApplicationType.NONE);
        var argumentos = new ArrayList<>(List.of(mas));
        argumentos.add("--spring.profiles.active=" + perfil);
        argumentos.add("--aportaya.servicios.credencial-obligatoria=false");
        try (var contexto = aplicacion.run(argumentos.toArray(String[]::new))) {
            return contexto.getEnvironment().getProperty("aportaya.servicios.credencial-obligatoria");
        }
    }

    @Test
    @DisplayName("fuera de local y test no se puede apagar, ni con el perfil mal escrito o ausente")
    void productivo() {
        assertThat(valorCon("production")).isEqualTo("true");
        assertThat(valorCon("staging")).isEqualTo("true");
        assertThat(valorCon("local,production")).isEqualTo("true");
        assertThat(valorCon("prod")).as("un perfil mal escrito").isEqualTo("true");
        assertThat(valorCon("produccion")).isEqualTo("true");
        assertThat(valorCon("LOCAL")).as("para Spring no es el perfil local").isEqualTo("true");
        assertThat(valorCon("", "--EXIGIR_CUENTA_DE_SERVICIO=false"))
                .as("desplegado sin perfil")
                .isEqualTo("true");
    }

    @Test
    @DisplayName("en local y test vale lo que diga la variable")
    void dePrueba() {
        assertThat(valorCon("local")).isEqualTo("false");
        assertThat(valorCon("test")).isEqualTo("false");
        assertThat(valorCon("")).as("una prueba sin perfil").isEqualTo("false");
    }
}
