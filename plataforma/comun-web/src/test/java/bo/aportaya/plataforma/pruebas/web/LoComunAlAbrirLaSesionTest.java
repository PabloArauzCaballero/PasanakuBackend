package bo.aportaya.plataforma.pruebas.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.ServiceLoader;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.platform.launcher.LauncherSessionListener;

/** Si deja de usar lo que dice o deja de estar registrado, las pruebas vuelven a caer por tiempo sin aviso. */
class LoComunAlAbrirLaSesionTest {

    @Test
    @DisplayName("esta registrado, y usa de verdad los dobles y el cliente HTTP: no calienta en vacio")
    void calienta() throws Exception {
        assertThat(ServiceLoader.load(LauncherSessionListener.class))
                .hasAtLeastOneElementOfType(LoComunAlAbrirLaSesion.class);
        assertThat(LoComunAlAbrirLaSesion.dobles()).isNotNull();
        assertThat(LoComunAlAbrirLaSesion.clienteHttp()).isEqualTo(Map.of("listo", List.of(true)));
    }
}
