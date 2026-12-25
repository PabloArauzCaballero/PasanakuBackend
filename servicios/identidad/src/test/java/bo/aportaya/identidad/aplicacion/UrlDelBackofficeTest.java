package bo.aportaya.identidad.aplicacion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * L4 · {@code aportaya.acceso.url-backoffice} (URL_BACKOFFICE) is validated when {@link EmisorDeInvitaciones} is
 * built, so a wrong value stops identidad at startup instead of mailing broken operator invitations.
 */
class UrlDelBackofficeTest {

    private static final String[] PRODUCCION = {"production"};
    private static final String[] SIN_PERFIL = {};
    private static final String[] LOCAL = {"local"};

    @Test
    @DisplayName("correcto: una URL https publica pasa (y se le quita la barra final al armar el enlace)")
    void correcto() {
        assertThat(EmisorDeInvitaciones.validarUrlDelBackoffice(PRODUCCION, " https://backoffice.aportaya.example/ "))
                .isEqualTo("https://backoffice.aportaya.example/");
        assertThat(EmisorDeInvitaciones.enlace("https://backoffice.aportaya.example/", "tok"))
                .isEqualTo("https://backoffice.aportaya.example/acceso/invitacion#token=tok");
    }

    @Test
    @DisplayName("limite: en el perfil local, localhost esta permitido (el valor de desarrollo)")
    void localPermiteLocalhost() {
        assertThat(EmisorDeInvitaciones.validarUrlDelBackoffice(LOCAL, "http://localhost:4200"))
                .isEqualTo("http://localhost:4200");
    }

    @Test
    @DisplayName("invalido: vacia o en blanco NO arranca, con o sin perfil, y el mensaje nombra URL_BACKOFFICE")
    void vacia() {
        for (String[] perfiles : new String[][] {PRODUCCION, SIN_PERFIL, LOCAL}) {
            for (String valor : new String[] {null, "", "   "}) {
                assertThatThrownBy(() -> EmisorDeInvitaciones.validarUrlDelBackoffice(perfiles, valor))
                        .isInstanceOf(IllegalStateException.class)
                        .hasMessageContaining("URL_BACKOFFICE");
            }
        }
    }

    @Test
    @DisplayName("invalido: una URL que no es http(s) absoluta NO arranca")
    void noEsHttp() {
        for (String valor : new String[] {"backoffice.aportaya.example", "ftp://backoffice", "javascript:alert(1)"}) {
            assertThatThrownBy(() -> EmisorDeInvitaciones.validarUrlDelBackoffice(PRODUCCION, valor))
                    .hasMessageContaining("http(s) absoluta");
        }
    }

    @Test
    @DisplayName("invalido: localhost, 127.x, [::1] o *.localhost fuera de local NO arranca (tambien sin perfil)")
    void localhostFueraDeLocal() {
        for (String valor : new String[] {
            "http://localhost:4200",
            "https://127.0.0.1",
            "http://[::1]:4200/",
            "https://app.localhost",
            "http://u@localhost"
        }) {
            for (String[] perfiles : new String[][] {PRODUCCION, SIN_PERFIL, {"local", "production"}}) {
                assertThatThrownBy(() -> EmisorDeInvitaciones.validarUrlDelBackoffice(perfiles, valor))
                        .as(valor)
                        .hasMessageContaining("localhost fuera del perfil local");
            }
        }
    }

    @Test
    @DisplayName("el application.yml no trae valor por defecto fuera del perfil local (sin el viejo localhost:4200)")
    void sinValorPorDefecto() throws Exception {
        String yml = Files.readString(Path.of("src/main/resources/application.yml"));
        String base = yml.substring(0, yml.indexOf("\n---"));
        assertThat(base).contains("url-backoffice: ${URL_BACKOFFICE:}");
        assertThat(base).doesNotContain("localhost:4200");
    }
}
