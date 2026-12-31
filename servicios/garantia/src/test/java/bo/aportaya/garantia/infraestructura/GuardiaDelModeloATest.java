package bo.aportaya.garantia.infraestructura;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.garantia.aplicacion.CierreDelFondoDelModeloA;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

/** El modelo A no se enciende mientras le falten piezas, en ningun entorno. */
class GuardiaDelModeloATest {

    private static final String BANDERA = "aportaya.modelo-a.habilitado";

    private final ApplicationContextRunner contexto = new ApplicationContextRunner()
            .withUserConfiguration(GuardiaDelModeloA.class, CierreDelFondoDelModeloA.class);

    @ParameterizedTest
    @ValueSource(strings = {"local", "test", "staging", "production"})
    @DisplayName("encendido no arranca, y el mensaje nombra todo lo que falta en vez del primer bean ausente")
    void encendidoNoArranca(String perfil) {
        contexto.withInitializer(c -> c.getEnvironment().setActiveProfiles(perfil))
                .withPropertyValues(BANDERA + "=true")
                .run(c -> {
                    assertThat(c).hasFailed();
                    assertThat(c.getStartupFailure())
                            .hasMessageContaining("MODELO_A_HABILITADO")
                            .hasMessageContaining(GuardiaDelModeloA.GUIA_PARA_ENCENDER)
                            .satisfies(e -> GuardiaDelModeloA.faltantes()
                                    .forEach(f -> assertThat(e.getMessage()).contains(f)));
                });
    }

    @Test
    @DisplayName("el reparto de recargos con deudas vivas figura entre lo que falta: sin el hay grupos que no cierran")
    void recargosConDeudaViva() {
        contexto.withPropertyValues(BANDERA + "=true").run(c -> assertThat(c.getStartupFailure())
                .hasMessageContaining("no hay reparto de recargos cuando quedan deudas vivas"));
    }

    @Test
    @DisplayName("apagado, o sin la variable, no molesta")
    void apagadoArranca() {
        contexto.withPropertyValues(BANDERA + "=false").run(c -> assertThat(c).hasNotFailed());
        contexto.run(c -> assertThat(c).hasNotFailed());
    }
}
