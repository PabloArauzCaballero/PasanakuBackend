package bo.aportaya.cumplimiento.cribados.infraestructura;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.cumplimiento.cribados.dominio.FuenteDeListas;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

/** Con el {@code application.yml} REAL del servicio: donde se instalan las listas simuladas y donde no pueden. */
class DobleDeListasSoloFueraDeProduccionTest {

    private static ApplicationContextRunner conPerfil(String perfil) {
        return new ApplicationContextRunner()
                .withInitializer(new ConfigDataApplicationContextInitializer())
                .withUserConfiguration(ConfiguracionDeFuenteDeListas.class)
                .withPropertyValues("spring.profiles.active=" + perfil);
    }

    @Test
    @DisplayName("correcto: en local (y TEST) se instalan las simuladas; en production, las que fallan cerrado")
    void porPerfil() {
        conPerfil("local")
                .run(c -> assertThat(c.getBean(FuenteDeListas.class)).isInstanceOf(FuenteDeListasDoble.class));
        conPerfil("production")
                .withPropertyValues("CRIBADO_DOBLE_DISPONIBLE=true")
                .run(c -> assertThat(c.getBean(FuenteDeListas.class)).isInstanceOf(FuenteDeListasNoConfigurada.class));
    }

    @Test
    @DisplayName(
            "inválido: en production no arranca si alguien fuerza las simuladas por entorno o sumando el perfil local")
    void forzadas() {
        conPerfil("production")
                .withPropertyValues("cumplimiento.cribado.doble.habilitado=true")
                .run(c -> assertThat(c).hasFailed());
        conPerfil("production,local").run(c -> assertThat(c).hasFailed());
    }
}
