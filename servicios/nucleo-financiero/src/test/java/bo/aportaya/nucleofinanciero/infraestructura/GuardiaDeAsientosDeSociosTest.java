package bo.aportaya.nucleofinanciero.infraestructura;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import bo.aportaya.nucleofinanciero.consumo.ConsumidorDeMayorDeSociosKafka;
import bo.aportaya.nucleofinanciero.socios.aplicacion.AsentarEnElMayorLoDelSocio;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.MapPropertySource;

class GuardiaDeAsientosDeSociosTest {

    private static final String ASIENTOS = "aportaya.contabilidad.consumo-de-asientos.habilitado=";
    private static final String SOCIOS = "aportaya.contabilidad.consumo-de-socios.habilitado=";

    private final ApplicationContextRunner contexto =
            new ApplicationContextRunner().withUserConfiguration(GuardiaDeAsientosDeSocios.class);

    @ParameterizedTest(name = "asientos={0}, socios={1}")
    @CsvSource({"true, true", "false, false", "false, true"})
    @DisplayName("arranca con los dos encendidos, o si no asienta nada")
    void arranca(boolean asientos, boolean socios) {
        contexto.withPropertyValues(ASIENTOS + asientos, SOCIOS + socios)
                .run(c -> assertThat(c).hasNotFailed());
    }

    @Test
    @DisplayName("no arranca si asienta y los negocios quedan afuera, apagados o sin declarar")
    void noArranca() {
        contexto.withPropertyValues(ASIENTOS + true, SOCIOS + false)
                .run(c -> assertThat(c).getFailure().rootCause().hasMessageContaining("CONSUMO_DE_SOCIOS_HABILITADO"));
        contexto.withPropertyValues(ASIENTOS + true).run(c -> assertThat(c).hasFailed());
    }

    /** El valor va tal como llega del entorno: {@code withPropertyValues} lo recorta. */
    private static ApplicationContextInitializer<ConfigurableApplicationContext> delEntorno(String valor) {
        return c -> c.getEnvironment()
                .getPropertySources()
                .addFirst(new MapPropertySource(
                        "entorno", Map.of("aportaya.contabilidad.consumo-de-socios.habilitado", valor)));
    }

    private ApplicationContextRunner conSocios(String valor) {
        return contexto.withPropertyValues(ASIENTOS + true)
                .withUserConfiguration(ConsumidorDeMayorDeSociosKafka.class)
                .withBean(AsentarEnElMayorLoDelSocio.class, () -> mock(AsentarEnElMayorLoDelSocio.class))
                .withInitializer(delEntorno(valor));
    }

    /** Las dos cosas a la vez, con el consumidor de verdad: si no se va a crear, la guarda no deja arrancar. */
    private void comprobar(String valor, boolean arrancaYConsume) {
        conSocios(valor).run(c -> {
            if (arrancaYConsume) {
                assertThat(c).hasNotFailed().hasSingleBean(ConsumidorDeMayorDeSociosKafka.class);
            } else {
                assertThat(c).getFailure().rootCause().hasMessageContaining("CONSUMO_DE_SOCIOS_HABILITADO");
            }
        });
        // Sin la guarda se ve lo que ella evita: el servicio arranca igual y el consumidor existe o no.
        new ApplicationContextRunner()
                .withUserConfiguration(ConsumidorDeMayorDeSociosKafka.class)
                .withBean(AsentarEnElMayorLoDelSocio.class, () -> mock(AsentarEnElMayorLoDelSocio.class))
                .withInitializer(delEntorno(valor))
                .run(c -> assertThat(c.getBeansOfType(ConsumidorDeMayorDeSociosKafka.class))
                        .hasSize(arrancaYConsume ? 1 : 0));
    }

    @ParameterizedTest(name = "«{0}»")
    @ValueSource(strings = {"1", "on", "yes", "", " true", "true "})
    @DisplayName("rechaza arrancar con un valor que parece encendido y con el que Spring no crea el consumidor")
    void valorMalEscrito(String valor) {
        comprobar(valor, false);
    }

    @ParameterizedTest(name = "«{0}»")
    @ValueSource(strings = {"true", "TRUE", "True"})
    @DisplayName("arranca, y con el consumidor creado, en las formas de true que Spring reconoce")
    void valorBienEscrito(String valor) {
        comprobar(valor, true);
    }
}
