package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.nucleofinanciero.dominio.puertos.ProveedorDeRetiros;
import bo.aportaya.nucleofinanciero.dominio.puertos.SegundoFactor;
import bo.aportaya.nucleofinanciero.dominio.puertos.SimuladorDeDesembolso;
import bo.aportaya.nucleofinanciero.infraestructura.ConfiguracionDeSimulacionesParaPruebas;
import bo.aportaya.nucleofinanciero.infraestructura.DesembolsosProveedorLocal;
import bo.aportaya.nucleofinanciero.infraestructura.RetirosProveedorSimulado;
import bo.aportaya.nucleofinanciero.infraestructura.SegundoFactorLocal;
import bo.aportaya.nucleofinanciero.infraestructura.SegundoFactorStepUp;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

/**
 * Donde puede existir cada doble que simula dinero. Contexto minimo con las clases reales y sus condiciones; el servicio
 * entero en {@code production} lo levanta {@code ArranqueProduccionTest}.
 */
class ArranqueSimulacionesTest {

    private static final String DESEMBOLSO = "aportaya.retiro.desembolso.modo=prueba";

    private static ApplicationContextRunner con(String perfiles, String... propiedades) {
        return new ApplicationContextRunner()
                // Lo que SpringApplication pone solo: convertir «PT5S» y las URL de las propiedades.
                .withInitializer(c -> c.getBeanFactory()
                        .setConversionService(
                                org.springframework.boot.convert.ApplicationConversionService.getSharedInstance()))
                .withUserConfiguration(ConfiguracionDeSimulacionesParaPruebas.class)
                .withPropertyValues("spring.profiles.active=" + perfiles)
                .withPropertyValues(propiedades);
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"production", "staging", "local,production", "test,staging", "otro"})
    @DisplayName("fuera de un perfil de prueba, pedir cualquiera de las simulaciones impide arrancar")
    void noArranca(String perfiles) {
        con(perfiles, DESEMBOLSO).run(c -> assertThat(c).hasFailed());
        con(perfiles, "aportaya.qr.negocio-de-prueba.socio=5a5d0000-0000-4000-8000-0000000000a1")
                .run(c -> assertThat(c).getFailure().rootCause().hasMessageContaining("QR_NEGOCIO_DE_PRUEBA_SOCIO"));
        for (String acto : new String[] {"transferencia", "compra"}) {
            con(perfiles, "aportaya." + acto + ".exigir-segundo-factor=false")
                    .run(c -> assertThat(c).getFailure().rootCause().hasMessageContaining("segundo factor"));
        }
        for (String retiro :
                new String[] {"retiro.exigir-step-up-ligado", "socios.retiros.exigir-confirmacion-ligada"}) {
            con(perfiles, "aportaya." + retiro + "=false")
                    .run(c -> assertThat(c).getFailure().rootCause().hasMessageContaining("su importe y su destino"));
        }
        con(perfiles).run(c -> assertThat(c)
                .hasNotFailed()
                .hasSingleBean(RetirosProveedorSimulado.class)
                .doesNotHaveBean(SimuladorDeDesembolso.class));
    }

    @Test
    @DisplayName("en production el mensaje dice que flag sobra")
    void diceCual() {
        con("production", DESEMBOLSO)
                .run(c -> assertThat(c).getFailure().rootCause().hasMessageContaining("RETIRO_DESEMBOLSO_MODO"));
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"local", "test"})
    @DisplayName("en un perfil de prueba hace falta ADEMAS el flag: sin el, no hay simulador ni proveedor que pague")
    void enPrueba(String perfil) {
        con(perfil).run(c -> {
            assertThat(c).doesNotHaveBean(SimuladorDeDesembolso.class);
            assertThat(c.getBean(ProveedorDeRetiros.class).habilitado()).isFalse();
        });
        con(perfil, DESEMBOLSO).run(c -> {
            assertThat(c).hasSingleBean(ProveedorDeRetiros.class).hasSingleBean(DesembolsosProveedorLocal.class);
            assertThat(c.getBean(ProveedorDeRetiros.class).habilitado()).isTrue();
        });
    }

    @ParameterizedTest(name = "{0} doble-local={1} -> real={2}")
    @CsvSource({
        "local, false, true",
        "test, false, true",
        "local, true, false",
        "test, true, false",
        "production, true, true",
        "staging, true, true",
        "'local,production', true, true"
    })
    @DisplayName("segundo factor · siempre hay exactamente uno, y el doble solo con perfil de prueba y bandera")
    void segundoFactor(String perfiles, boolean doble, boolean real) {
        con(perfiles, "aportaya.mfa.doble-local=" + doble).run(c -> assertThat(c.getBean(SegundoFactor.class))
                .isInstanceOf(real ? SegundoFactorStepUp.class : SegundoFactorLocal.class));
    }
}
