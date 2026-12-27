package bo.aportaya.plataforma.web;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.mock.env.MockEnvironment;

/** Lo que la guarda lee es lo que Spring hace: se compara con Spring de verdad, no con una lista escrita a mano. */
class InterruptoresTest {

    @Configuration
    static class Prueba {
        @Bean
        @ConditionalOnProperty(name = "interruptor", havingValue = "true")
        String componente() {
            return "existe";
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"true", "TRUE", "True", " true", "true ", "false", "on", "1", "yes", "si", ""})
    @DisplayName("encendido coincide con lo que Spring crea, también con espacios y con valores que parecen verdaderos")
    void igualQueSpring(String valor) {
        new ApplicationContextRunner()
                .withUserConfiguration(Prueba.class)
                .withInitializer(c -> c.getEnvironment()
                        .getPropertySources()
                        .addFirst(new org.springframework.core.env.MapPropertySource(
                                "entorno", java.util.Map.of("interruptor", valor))))
                .run(c -> assertThat(Interruptores.encendido(valor)).isEqualTo(c.containsBean("componente")));
    }

    @ParameterizedTest
    @NullSource
    @DisplayName("sin valor está apagado")
    void sinValor(String valor) {
        assertThat(Interruptores.encendido(valor)).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"local", "test", "staging", "local,test"})
    @DisplayName("los perfiles sin dinero real no son producción")
    void conocidos(String perfiles) {
        assertThat(Interruptores.esProduccion(con(perfiles))).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"production", "prod", "Local", "local ", "local,production", "test,otro", ""})
    @DisplayName("lo que no se reconoce es producción: mal escrito, mezclado o sin perfil")
    void loDemas(String perfiles) {
        assertThat(Interruptores.esProduccion(con(perfiles))).isTrue();
    }

    private static MockEnvironment con(String perfiles) {
        var entorno = new MockEnvironment();
        if (!perfiles.isEmpty()) {
            entorno.setActiveProfiles(perfiles.split(","));
        }
        return entorno;
    }
}
