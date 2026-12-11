package bo.aportaya.identidad.infraestructura;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

/** D39: el interruptor del codigo por correo del operador solo se enciende con perfiles de prueba. */
class ConfiguracionDeFactorPorCorreoDeOperadorTest {

    private static boolean encendido(boolean pedido, String... perfiles) {
        var entorno = new MockEnvironment();
        entorno.setActiveProfiles(perfiles);
        return new ConfiguracionDeFactorPorCorreoDeOperador()
                .factorPorCorreoDeOperador(entorno, pedido)
                .encendido();
    }

    @Test
    @DisplayName("Dado el perfil local de TEST y la variable en true · Entonces queda encendido")
    void testLoEnciende() {
        assertThat(encendido(true, "local")).isTrue();
        assertThat(encendido(true, "test")).isTrue();
    }

    @Test
    @DisplayName(
            "Dado el perfil de produccion (solo, mezclado, en mayusculas o ninguno) y la variable en true · Entonces queda APAGADO")
    void produccionNuncaLoEnciende() {
        for (String[] perfiles :
                new String[][] {{"production"}, {"production", "local"}, {"PRODUCTION", "local"}, {"prod"}, {}}) {
            assertThat(encendido(true, perfiles))
                    .as("perfiles %s", Arrays.toString(perfiles))
                    .isFalse();
        }
    }

    @Test
    @DisplayName(
            "Dada la variable ausente o en false, aunque el perfil sea de TEST · Entonces queda APAGADO (por omision)")
    void apagadoPorOmision() {
        assertThat(encendido(false, "local")).isFalse();
    }
}
