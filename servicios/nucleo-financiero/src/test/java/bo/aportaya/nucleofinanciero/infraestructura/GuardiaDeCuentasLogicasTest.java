package bo.aportaya.nucleofinanciero.infraestructura;

import static org.assertj.core.api.Assertions.assertThat;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.core.env.MapPropertySource;

/** El libro no se apaga en silencio, y un mapeo de cuentas logicas sin confirmar no asienta dinero de produccion. */
@ExtendWith(OutputCaptureExtension.class)
class GuardiaDeCuentasLogicasTest {

    private static final String ASIENTOS = "aportaya.contabilidad.consumo-de-asientos.habilitado";
    private static final String APORTES = "aportaya.contabilidad.consumo-de-aportes.habilitado";
    private static final String SOCIOS = "aportaya.contabilidad.consumo-de-socios.habilitado";
    private static final String APTO = "aportaya.contabilidad.cuentas-logicas.apto-produccion";

    private static ApplicationContextRunner en(String perfil) {
        return new ApplicationContextRunner()
                .withUserConfiguration(GuardiaDeCuentasLogicas.class)
                .withBean(MeterRegistry.class, SimpleMeterRegistry::new)
                .withInitializer(c -> c.getEnvironment().setActiveProfiles(perfil));
    }

    private static String causaRaiz(Throwable t) {
        while (t.getCause() != null) {
            t = t.getCause();
        }
        return String.valueOf(t.getMessage());
    }

    private static double medida(org.springframework.context.ApplicationContext c, String consumo) {
        return c.getBean(MeterRegistry.class)
                .get(GuardiaDeCuentasLogicas.MEDIDA)
                .tag("consumo", consumo)
                .gauge()
                .value();
    }

    @Test
    @DisplayName("arranca en produccion con los consumos encendidos y el mapeo confirmado por contabilidad")
    void arrancaConTodoConfirmado() {
        en("production").withPropertyValues(ASIENTOS + "=true", APTO + "=true").run(c -> {
            assertThat(c).hasNotFailed();
            assertThat(medida(c, "asientos")).isEqualTo(1);
            assertThat(medida(c, "aportes")).isEqualTo(1);
        });
    }

    /** {@code withPropertyValues} recorta: el valor va tal como llega del entorno. */
    private static ApplicationContextRunner con(ApplicationContextRunner runner, String propiedad, String valor) {
        return runner.withInitializer(c -> c.getEnvironment()
                .getPropertySources()
                .addFirst(new MapPropertySource("entorno", Map.of(propiedad, valor))));
    }

    @ParameterizedTest
    @ValueSource(strings = {"prod", "Production", "otro", "local,production"})
    @DisplayName("rechaza un perfil que no reconoce con los asientos apagados: cuenta como produccion")
    void perfilDesconocido(String perfiles) {
        new ApplicationContextRunner()
                .withUserConfiguration(GuardiaDeCuentasLogicas.class)
                .withInitializer(c -> c.getEnvironment().setActiveProfiles(perfiles.split(",")))
                .withPropertyValues(ASIENTOS + "=false", APTO + "=true")
                .run(c -> assertThat(c).hasFailed());
    }

    @ParameterizedTest
    @ValueSource(strings = {"false", "on", "1", "", " true", "true "})
    @DisplayName("rechaza arrancar en produccion con los aportes en un valor que Spring no toma por encendido")
    void rechazaProduccionConAportesMalEscritos(String valor) {
        con(en("production").withPropertyValues(ASIENTOS + "=true", APTO + "=true"), APORTES, valor)
                .run(c -> assertThat(c).hasFailed());
    }

    @ParameterizedTest
    @ValueSource(strings = {"false", "on", "1", "", " true", "true "})
    @DisplayName(
            "rechaza arrancar en produccion con los asientos apagados, tambien si el valor parece encendido y Spring no lo toma")
    void rechazaProduccionSinAsientos(String valor) {
        con(en("production").withPropertyValues(APTO + "=true"), ASIENTOS, valor)
                .run(c -> {
                    assertThat(c).hasFailed();
                    assertThat(causaRaiz(c.getStartupFailure()))
                            .contains("CONSUMO_DE_ASIENTOS_HABILITADO", "ponelo en true")
                            .doesNotContain("apagá");
                });
    }

    @Test
    @DisplayName("rechaza arrancar en produccion si la variable falta: la omision del servicio es apagado")
    void rechazaProduccionSinLaVariable() {
        en("production").withPropertyValues(APTO + "=true").run(c -> assertThat(c)
                .hasFailed());
    }

    @Test
    @DisplayName("rechaza arrancar en produccion con el consumo de aportes apagado")
    void rechazaProduccionSinAportes() {
        en("production")
                .withPropertyValues(ASIENTOS + "=true", APORTES + "=false", APTO + "=true")
                .run(c -> {
                    assertThat(c).hasFailed();
                    assertThat(causaRaiz(c.getStartupFailure())).contains("CONSUMO_DE_APORTES_HABILITADO");
                });
    }

    @ParameterizedTest
    @ValueSource(strings = {APTO + "=false", "sin.la.marca=x"})
    @DisplayName("rechaza arrancar en produccion con el mapeo sin confirmar, y el mensaje no propone apagar el consumo")
    void rechazaProduccionConMapeoSinConfirmar(String marca) {
        en("production").withPropertyValues(ASIENTOS + "=true", marca).run(c -> {
            assertThat(c).hasFailed();
            assertThat(causaRaiz(c.getStartupFailure()))
                    .contains("CUENTAS_LOGICAS_APTO_PRODUCCION", "Apagar el consumo no es una salida");
        });
    }

    @Test
    @DisplayName("fuera de produccion arranca con los asientos apagados, lo advierte y lo informa en 0")
    void adviertePeroArrancaEnDesarrollo(CapturedOutput salida) {
        en("local").withPropertyValues(ASIENTOS + "=false").run(c -> {
            assertThat(c).hasNotFailed();
            assertThat(medida(c, "asientos")).isZero();
            assertThat(medida(c, "aportes")).isEqualTo(1);
        });
        assertThat(salida).contains("CONSUMO_DE_ASIENTOS_HABILITADO", "el libro contable no se entera");
    }

    @Test
    @DisplayName("fuera de produccion, encendido y con el mapeo sin confirmar (TEST), arranca sin advertir")
    void arrancaEnTestConMapeoSintetico(CapturedOutput salida) {
        en("local").withPropertyValues(ASIENTOS + "=true", APTO + "=false").run(c -> assertThat(c)
                .hasNotFailed());
        assertThat(salida).doesNotContain("el libro contable no se entera");
    }

    @ParameterizedTest(name = "«{0}» -> {1}")
    @CsvSource(
            ignoreLeadingAndTrailingWhitespace = false,
            value = {"true,1", "TRUE,1", "false,0", "1,0", "on,0", "true ,0", "'',0"})
    @DisplayName("informa el consumo de socios como lo ve Spring, para que la alarma del libro apagado tambien lo mire")
    void informaElDeSocios(String valor, double esperado) {
        con(en("local").withPropertyValues(ASIENTOS + "=true"), SOCIOS, valor)
                .run(c -> assertThat(medida(c, "socios")).isEqualTo(esperado));
        en("local").withPropertyValues(ASIENTOS + "=true").run(c -> assertThat(medida(c, "socios"))
                .isZero());
    }
}
