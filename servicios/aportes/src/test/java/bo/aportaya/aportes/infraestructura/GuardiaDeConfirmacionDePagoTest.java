package bo.aportaya.aportes.infraestructura;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class GuardiaDeConfirmacionDePagoTest {

    @ParameterizedTest(name = "perfil {0}, exigir={1} -> arranca={2}")
    @CsvSource({
        "production,false,false",
        "staging,false,false",
        "production,true,true",
        "local,false,true",
        "test,false,true"
    })
    @DisplayName("fuera de un perfil de prueba, apagar la confirmacion de la cuota impide arrancar")
    void soloEnPrueba(String perfil, String exigir, boolean arranca) {
        new ApplicationContextRunner()
                .withUserConfiguration(GuardiaDeConfirmacionDePago.class)
                .withPropertyValues(
                        "spring.profiles.active=" + perfil, "aportaya.pago-con-saldo.exigir-segundo-factor=" + exigir)
                .run(c -> {
                    if (arranca) {
                        assertThat(c).hasNotFailed();
                    } else {
                        assertThat(c).getFailure().rootCause().hasMessageContaining("CUOTA_EXIGIR_SEGUNDO_FACTOR");
                    }
                });
    }
}
