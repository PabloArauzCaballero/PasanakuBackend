package bo.aportaya.plataforma.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Arrays;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.context.annotation.Configuration;

/** El arranque real de Spring con un application.yml de juguete (interruptores/interruptores.yml). */
class InterruptoresEstrictosTest {

    @Configuration
    static class Vacia {}

    private static String valorCon(String propiedad, String... argumentos) {
        var aplicacion = new SpringApplication(Vacia.class);
        aplicacion.setWebApplicationType(WebApplicationType.NONE);
        var todos = Stream.concat(
                Arrays.stream(argumentos),
                Stream.of("--spring.config.location=classpath:interruptores/interruptores.yml"));
        try (var contexto = aplicacion.run(todos.toArray(String[]::new))) {
            return contexto.getEnvironment().getProperty(propiedad);
        }
    }

    @Test
    @DisplayName("true, false y ausente arrancan con su valor")
    void validos() {
        assertThat(valorCon("aportaya.registro.habilitado")).isEqualTo("true");
        assertThat(valorCon("aportaya.registro.habilitado", "--REGISTRO_HABILITADO=false"))
                .isEqualTo("false");
        assertThat(valorCon("aportaya.proteccion.exigir", "--PROTECCION_EXIGIR=true"))
                .isEqualTo("true");
    }

    @ParameterizedTest
    @ValueSource(strings = {"true ", " true", "TRUE", "True", "1", "si", "yes", "on", "0", "no", "\"true\"", "", " "})
    @DisplayName("cualquier otro valor no arranca, dice cual es y no lo muestra")
    void invalidos(String valor) {
        assertThatThrownBy(() -> valorCon("x", "--REGISTRO_HABILITADO=" + valor))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("REGISTRO_HABILITADO (aportaya.registro.habilitado)")
                .hasMessageNotContaining("PROTECCION_EXIGIR");
        assertThatThrownBy(() -> valorCon("x", "--aportaya.literal.encendido=" + valor))
                .hasMessageContaining("aportaya.literal.encendido");
        assertThatThrownBy(() -> valorCon("x", "--TRAZAS_HABILITADAS=clave-pegada-por-error"))
                .hasMessageNotContaining("clave-pegada-por-error");
    }

    @Test
    @DisplayName("un valor con un marcador sin resolver no se repite en el error")
    void marcador() {
        assertThatThrownBy(() -> valorCon("x", "--REGISTRO_HABILITADO=clave-pegada${no-existe}"))
                .hasMessageContaining("REGISTRO_HABILITADO")
                .hasMessageNotContaining("clave-pegada")
                .hasNoCause();
    }

    @Test
    @DisplayName("una variable mal cargada se ve aunque otra fuente la tape")
    void tapada() {
        assertThatThrownBy(() -> valorCon("x", "--REGISTRO_HABILITADO=si", "--aportaya.registro.habilitado=true"))
                .hasMessageContaining("REGISTRO_HABILITADO");
    }

    @Test
    @DisplayName("el que no tiene omision puede faltar (lo decide su guardia), pero no estar mal escrito")
    void sinOmision() {
        assertThat(valorCon("aportaya.dinero-real.habilitado")).isEmpty();
        assertThatThrownBy(() -> valorCon("x", "--DINERO_REAL_HABILITADO=false "))
                .hasMessageContaining("DINERO_REAL_HABILITADO");
    }

    @Test
    @DisplayName("lo que no es un interruptor no se toca")
    void ajenos() {
        assertThat(valorCon("aportaya.pasarela.modo", "--PASARELA_MODO=otra cosa "))
                .isEqualTo("otra cosa ");
    }
}
