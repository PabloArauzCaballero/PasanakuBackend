package bo.aportaya.identidad.socios.infraestructura;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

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
}
