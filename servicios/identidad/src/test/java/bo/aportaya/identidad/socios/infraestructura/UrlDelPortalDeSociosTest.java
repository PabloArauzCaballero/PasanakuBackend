package bo.aportaya.identidad.socios.infraestructura;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.ClassPathResource;

/** MKT Ola 2 · CU-145: la URL del portal de socios se valida al arrancar (regla 90.3.4, L3.H1.M1). */
class UrlDelPortalDeSociosTest {

    @Test
    @DisplayName("vacia en un perfil que no es local (test, prod o sin perfil): identidad no arranca")
    void vaciaFueraDeLocalNoArranca() {
        for (String[] perfiles : new String[][] {{"test"}, {"prod"}, {}, {"local", "test"}}) {
            assertThatThrownBy(() -> new UrlDelPortalDeSocios(perfiles, " "))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("PORTAL_SOCIOS_URL");
        }
        assertThatThrownBy(() -> new UrlDelPortalDeSocios(new String[] {"test"}, null))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    @DisplayName("vacia en local: arranca, pero invitar a un socio falla cerrado en vez de mandar un enlace roto")
    void vaciaEnLocalArrancaYFallaAlUsarla() {
        var url = new UrlDelPortalDeSocios(new String[] {"local"}, "");
        assertThatThrownBy(url::valor).isInstanceOf(IllegalStateException.class);
    }

    @Test
    @DisplayName("una URL que no es http(s) absoluta no arranca")
    void noHttpNoArranca() {
        assertThatThrownBy(() -> new UrlDelPortalDeSocios(new String[] {"test"}, "portal.ejemplo.invalid"))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    @DisplayName("con URL valida devuelve la URL sin espacios")
    void validaSeUsa() {
        assertThat(new UrlDelPortalDeSocios(new String[] {"test"}, " https://portal.ejemplo.invalid ").valor())
                .isEqualTo("https://portal.ejemplo.invalid");
    }

    // ---- R0-H10

    @Test
    @DisplayName("R0-H10 · application.yml no trae default para la URL (solo el documento del perfil local la pone)")
    void sinDefaultEnApplicationYml() throws Exception {
        List<PropertySource<?>> documentos =
                new YamlPropertySourceLoader().load("application", new ClassPathResource("application.yml"));
        Object base = documentos.get(0).getProperty(UrlDelPortalDeSocios.PROPIEDAD);
        assertThat(base).hasToString("${PORTAL_SOCIOS_URL:}");
        assertThat(documentos)
                .filteredOn(d -> "local".equals(d.getProperty("spring.config.activate.on-profile")))
                .singleElement()
                .extracting(d -> String.valueOf(d.getProperty(UrlDelPortalDeSocios.PROPIEDAD)))
                .asString()
                .contains("localhost:4300");
    }

    @Test
    @DisplayName("R0-H10 · una URL a localhost/127.x/[::1] fuera de local no arranca")
    void localhostFueraDeLocalNoArranca() {
        for (String url : new String[] {
            "http://localhost:4300", "https://127.0.0.1", "http://[::1]:4300/x", "http://portal.localhost/"
        }) {
            assertThatThrownBy(() -> new UrlDelPortalDeSocios(new String[] {"test"}, url))
                    .as(url)
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("localhost");
            assertThatThrownBy(() -> new UrlDelPortalDeSocios(new String[] {}, url))
                    .as(url)
                    .isInstanceOf(IllegalStateException.class);
        }
    }

    @Test
    @DisplayName(
            "R0-H10 · localhost en el perfil local se acepta; un host que solo empieza con «localhost» no es local")
    void localhostEnLocal() {
        assertThat(new UrlDelPortalDeSocios(new String[] {"local"}, "http://localhost:4300").valor())
                .isEqualTo("http://localhost:4300");
        assertThat(new UrlDelPortalDeSocios(new String[] {"prod"}, "https://localhost-portal.ejemplo.invalid").valor())
                .isEqualTo("https://localhost-portal.ejemplo.invalid");
    }
}
