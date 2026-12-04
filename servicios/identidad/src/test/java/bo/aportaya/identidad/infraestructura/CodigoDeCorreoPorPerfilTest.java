package bo.aportaya.identidad.infraestructura;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

/**
 * Decision P2 de Pablo (2026-12-04): codigo de correo fijo SOLO en TEST. TEST corre con el perfil {@code local}
 * (despliegue/TEST.md). Sin base ni red: solo que bean de codigo existe en cada perfil.
 */
class CodigoDeCorreoPorPerfilTest {

    private static final String FIJO = ConfiguracionDeCodigoDeCorreo.PROPIEDAD + "=246810";

    private final ApplicationContextRunner runner =
            new ApplicationContextRunner().withUserConfiguration(ConfiguracionDeCodigoDeCorreo.class);

    @Test
    @DisplayName("correcto: en local (TEST) con la propiedad, el codigo es el fijo del entorno")
    void fijoEnLocal() {
        for (String perfil : new String[] {"local", "test"}) {
            runner.withPropertyValues("spring.profiles.active=" + perfil, FIJO).run(ctx -> {
                GeneradorDeCodigoDeCorreo codigos = ctx.getBean(GeneradorDeCodigoDeCorreo.class);
                assertThat(codigos).isInstanceOf(CodigoDeCorreoFijo.class);
                assertThat(codigos.nuevo()).isEqualTo("246810");
                assertThat(codigos.toString()).doesNotContain("246810");
            });
        }
    }

    @Test
    @DisplayName("invalido: con production o staging el codigo es aleatorio y la propiedad no tiene efecto")
    void aleatorioEnProduccion() {
        for (String perfil : new String[] {"production", "staging"}) {
            runner.withPropertyValues("spring.profiles.active=" + perfil, FIJO).run(ctx -> {
                GeneradorDeCodigoDeCorreo codigos = ctx.getBean(GeneradorDeCodigoDeCorreo.class);
                assertThat(codigos).isInstanceOf(CodigoDeCorreoAleatorio.class);
                Set<String> vistos = new HashSet<>();
                for (int i = 0; i < 20; i++) {
                    String codigo = codigos.nuevo();
                    assertThat(codigo).matches("\\d{6}");
                    vistos.add(codigo);
                }
                // Veinte codigos de SecureRandom no repiten siempre el mismo (ni el fijo).
                assertThat(vistos).hasSizeGreaterThan(1);
            });
        }
    }

    @Test
    @DisplayName("limite: en local sin la propiedad o vacia, o sin perfil, el codigo sigue siendo aleatorio")
    void aleatorioSinPropiedad() {
        runner.withPropertyValues("spring.profiles.active=local")
                .run(ctx -> assertThat(ctx.getBean(GeneradorDeCodigoDeCorreo.class))
                        .isInstanceOf(CodigoDeCorreoAleatorio.class));
        runner.withPropertyValues("spring.profiles.active=local", ConfiguracionDeCodigoDeCorreo.PROPIEDAD + "=")
                .run(ctx -> assertThat(ctx.getBean(GeneradorDeCodigoDeCorreo.class))
                        .isInstanceOf(CodigoDeCorreoAleatorio.class));
        runner.withPropertyValues(FIJO).run(ctx -> assertThat(ctx.getBean(GeneradorDeCodigoDeCorreo.class))
                .isInstanceOf(CodigoDeCorreoAleatorio.class));
    }

    @Test
    @DisplayName("invalido: un codigo fijo que no es de seis digitos impide arrancar y no se muestra en el error")
    void fijoMalFormado() {
        runner.withPropertyValues("spring.profiles.active=local", ConfiguracionDeCodigoDeCorreo.PROPIEDAD + "=12ab")
                .run(ctx -> {
                    assertThat(ctx).hasFailed();
                    assertThat(ctx.getStartupFailure()).rootCause().hasMessageNotContaining("12ab");
                });
    }
}
