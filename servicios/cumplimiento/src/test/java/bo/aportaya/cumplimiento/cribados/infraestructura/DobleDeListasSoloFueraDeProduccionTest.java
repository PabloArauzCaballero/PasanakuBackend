package bo.aportaya.cumplimiento.cribados.infraestructura;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.cumplimiento.cribados.dominio.FuenteDeListas;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

/** Con el {@code application.yml} REAL del servicio: donde se instalan las listas simuladas y donde no pueden. */
class DobleDeListasSoloFueraDeProduccionTest {

    private static final String VARIABLE = "CRIBADO_LISTAS_SIMULADAS=true";

    private static ApplicationContextRunner conPerfil(String perfil) {
        return new ApplicationContextRunner()
                .withInitializer(new ConfigDataApplicationContextInitializer())
                .withUserConfiguration(ConfiguracionDeFuenteDeListas.class)
                .withPropertyValues("spring.profiles.active=" + perfil);
    }

    @Test
    @DisplayName("límite: sin la variable ningún perfil prende las simuladas; se usan las que fallan cerrado")
    void sinVariable() {
        for (String perfil : new String[] {"local", "test", "staging", "production"}) {
            conPerfil(perfil)
                    .withPropertyValues("CRIBADO_DOBLE_DISPONIBLE=true")
                    .run(c -> assertThat(c.getBean(FuenteDeListas.class))
                            .isInstanceOf(FuenteDeListasNoConfigurada.class));
        }
    }

    @Test
    @DisplayName("correcto: con la variable, en local (el perfil de TEST) se instalan las simuladas y lo dicen")
    void conVariable() {
        conPerfil("local").withPropertyValues(VARIABLE).run(c -> {
            FuenteDeListas fuente = c.getBean(FuenteDeListas.class);
            assertThat(fuente).isInstanceOf(FuenteDeListasDoble.class);
            assertThat(fuente.vigentes().simuladas()).isTrue();
        });
    }

    @Test
    @DisplayName(
            "inválido: con la variable, en production o staging el servicio no arranca, ni sumando el perfil local")
    void forzadas() {
        for (String perfil : new String[] {"production", "staging", "production,local", "local,staging"}) {
            conPerfil(perfil).withPropertyValues(VARIABLE).run(c -> assertThat(c)
                    .hasFailed()
                    .getFailure()
                    .rootCause()
                    .hasMessageContaining("CRIBADO_LISTAS_SIMULADAS"));
        }
    }
}
