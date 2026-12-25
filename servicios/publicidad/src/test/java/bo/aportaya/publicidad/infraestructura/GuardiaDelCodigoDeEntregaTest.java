package bo.aportaya.publicidad.infraestructura;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class GuardiaDelCodigoDeEntregaTest {

    private static ApplicationContextRunner con(String perfil, String pepper) {
        return new ApplicationContextRunner()
                .withUserConfiguration(GuardiaDelCodigoDeEntrega.class)
                .withPropertyValues("spring.profiles.active=" + perfil, "aportaya.publicidad.entrega.pepper=" + pepper);
    }

    @Test
    @DisplayName("en produccion no arranca sin el secreto de los codigos, y el error nombra la variable")
    void sinSecreto() {
        con("production", "")
                .run(c -> assertThat(c).getFailure().rootCause().hasMessageContaining("PUBLICIDAD_ENTREGA_PEPPER"));
    }

    @Test
    @DisplayName("con el secreto arranca en produccion, y sin el arranca fuera de ella")
    void arranca() {
        con("production", "secreto-sintetico-de-las-pruebas-de-entrega")
                .run(c -> assertThat(c).hasNotFailed());
        con("local", "").run(c -> assertThat(c).hasNotFailed());
    }
}
