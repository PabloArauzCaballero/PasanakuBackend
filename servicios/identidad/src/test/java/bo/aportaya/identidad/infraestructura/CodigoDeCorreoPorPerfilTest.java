package bo.aportaya.identidad.infraestructura;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

/**
 * Decision P2 de Pablo (2026-12-04): codigo de correo fijo SOLO en TEST. TEST corre con el perfil {@code local}
 * (despliegue/TEST.md). Sin base ni red: solo que bean de codigo existe en cada perfil.
 */
@ExtendWith(OutputCaptureExtension.class)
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
        for (String perfil : new String[] {"production", "prod", "staging"}) {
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

    @Test
    @DisplayName("invalido: con un perfil productivo combinado con local o test el codigo fijo no se activa")
    void perfilesCombinados() {
        for (String perfiles : new String[] {
            "production,local",
            "local,production",
            "prod,local",
            "staging,local",
            "test,staging",
            "local,test,prod",
            "PRODUCTION,local",
            "Production,local",
            "produccion,local",
            "Prod,test",
            "local,cualquiera"
        }) {
            runner.withPropertyValues("spring.profiles.active=" + perfiles, FIJO)
                    .run(ctx -> assertThat(ctx.getBean(GeneradorDeCodigoDeCorreo.class))
                            .as(perfiles)
                            .isInstanceOf(CodigoDeCorreoAleatorio.class));
        }
    }

    @Test
    @DisplayName("limite: con el codigo fijo activo queda un WARN al arrancar sin el valor, y no se manda correo")
    void avisoSinValor(CapturedOutput salida) {
        runner.withPropertyValues("spring.profiles.active=local", FIJO).run(ctx -> {
            assertThat(ctx.getBean(GeneradorDeCodigoDeCorreo.class).seEnviaPorCorreo())
                    .isFalse();
        });
        assertThat(salida.getOut() + salida.getErr())
                .contains("Codigo de correo FIJO activo")
                .doesNotContain("246810");
        runner.withPropertyValues("spring.profiles.active=production,local", FIJO)
                .run(ctx -> {
                    assertThat(ctx.getBean(GeneradorDeCodigoDeCorreo.class).seEnviaPorCorreo())
                            .isTrue();
                });
        assertThat(salida.getOut() + salida.getErr()).contains("se IGNORA").doesNotContain("246810");
    }
}
