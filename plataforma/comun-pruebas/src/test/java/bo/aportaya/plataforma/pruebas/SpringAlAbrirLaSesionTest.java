package bo.aportaya.plataforma.pruebas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ServiceLoader;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.platform.launcher.LauncherSessionListener;
import org.springframework.boot.logging.LoggingSystem;

/** Si el calentamiento deja de arrancar Spring o deja de estar registrado, las pruebas vuelven a caer por tiempo sin aviso. */
class SpringAlAbrirLaSesionTest {

    @Test
    @DisplayName("esta registrado, y arranca y falla de verdad: no calienta en vacio")
    void calienta() {
        assertThat(ServiceLoader.load(LauncherSessionListener.class))
                .hasAtLeastOneElementOfType(SpringAlAbrirLaSesion.class);
        try (var contexto = SpringAlAbrirLaSesion.arrancar(false)) {
            assertThat(contexto.getEnvironment().getProperty("primer.arranque")).isEqualTo("listo");
        }
        assertThatThrownBy(() -> SpringAlAbrirLaSesion.arrancar(true)).hasMessageContaining("a proposito");
    }

    @Test
    @DisplayName("no deja rastro: ni la salida cambiada ni el registro apagado")
    void sinRastro() {
        var salida = System.out;
        new SpringAlAbrirLaSesion().launcherSessionOpened(null);
        assertThat(System.out).isSameAs(salida);
        assertThat(System.getProperty(LoggingSystem.SYSTEM_PROPERTY)).isNull();
    }
}
