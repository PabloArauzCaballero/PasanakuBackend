package bo.aportaya.entregas.infraestructura;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.entregas.dominio.puertos.VerificadorDeCuentaDePrueba;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

/**
 * CORR-A H2 · la validacion SIMULADA de cuentas de cobro existe solo en local/test, y en produccion no arranca (mismo
 * patron que {@code GuardiaDeRecargaDePruebaTest} de nucleo-financiero).
 */
class GuardiaDeVerificacionDePruebaTest {

    private static final String MODO = "aportaya.cuentas.verificacion.modo";
    private static final String TERMINACION = "aportaya.cuentas.verificacion.terminacion-rechazada=0000";

    private ApplicationContextRunner en(String perfil) {
        return new ApplicationContextRunner()
                .withUserConfiguration(GuardiaDeVerificacionDePrueba.class, VerificadorDeCuentaLocal.class)
                .withInitializer(c -> c.getEnvironment().setActiveProfiles(perfil));
    }

    private static String causaRaiz(Throwable t) {
        while (t.getCause() != null) {
            t = t.getCause();
        }
        return String.valueOf(t.getMessage());
    }

    @Test
    @DisplayName("CORR-A H2 · inválido: rechaza arrancar en produccion con modo=prueba y nombra la propiedad")
    void rechazaPruebaEnProduccion() {
        en("production").withPropertyValues(MODO + "=prueba", TERMINACION).run(c -> {
            assertThat(c).hasFailed();
            assertThat(causaRaiz(c.getStartupFailure())).contains("aportaya.cuentas.verificacion.modo=prueba");
        });
    }

    @Test
    @DisplayName("CORR-A H2 · límite: en produccion sin la propiedad arranca y el doble NO existe")
    void produccionSinDoble() {
        en("production").run(c -> {
            assertThat(c).hasNotFailed();
            assertThat(c).doesNotHaveBean(VerificadorDeCuentaDePrueba.class);
        });
    }

    @Test
    @DisplayName("CORR-A H2 · correcto: en TEST (perfil local) con modo=prueba el doble existe")
    void localConDoble() {
        en("local").withPropertyValues(MODO + "=prueba", TERMINACION).run(c -> {
            assertThat(c).hasNotFailed();
            assertThat(c).hasSingleBean(VerificadorDeCuentaDePrueba.class);
        });
    }

    @Test
    @DisplayName("CORR-A H2 · límite: en local sin la propiedad el doble no existe (la ruta responde 404)")
    void localSinPropiedad() {
        en("local").run(c -> {
            assertThat(c).hasNotFailed();
            assertThat(c).doesNotHaveBean(VerificadorDeCuentaDePrueba.class);
        });
    }

    @Test
    @DisplayName("CORR-A H2 · el doble decide con el enmascarado: la terminacion configurada se rechaza")
    void decideConElEnmascarado() {
        var doble = new VerificadorDeCuentaLocal("0000");
        assertThat(doble.decidir("****4321")).isEqualTo("VERIFICADA");
        assertThat(doble.decidir("****0000")).isEqualTo("RECHAZADA");
    }

    @Test
    @DisplayName("CORR-A H2 · inválido: una terminacion que no es de cuatro digitos no arranca")
    void terminacionInvalida() {
        en("local")
                .withPropertyValues(MODO + "=prueba", "aportaya.cuentas.verificacion.terminacion-rechazada=12")
                .run(c -> assertThat(c).hasFailed());
    }
}
