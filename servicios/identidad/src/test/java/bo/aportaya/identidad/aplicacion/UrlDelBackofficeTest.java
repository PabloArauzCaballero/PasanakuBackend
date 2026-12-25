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

    private static final boolean DESPLEGADO = false;
    private static final boolean DESCARTABLE = true;

    @Test
    @DisplayName("correcto: una URL https publica pasa (y se le quita la barra final al armar el enlace)")
    void correcto() {
        assertThat(EmisorDeInvitaciones.validarUrlDelBackoffice(DESPLEGADO, " https://backoffice.aportaya.example/ "))
                .isEqualTo("https://backoffice.aportaya.example/");
        assertThat(EmisorDeInvitaciones.enlace("https://backoffice.aportaya.example/", "tok"))
                .isEqualTo("https://backoffice.aportaya.example/acceso/invitacion#token=tok");
    }

    @Test
    @DisplayName("limite: en un entorno descartable, localhost esta permitido (el valor de desarrollo)")
    void localPermiteLocalhost() {
        assertThat(EmisorDeInvitaciones.validarUrlDelBackoffice(DESCARTABLE, "http://localhost:4200"))
                .isEqualTo("http://localhost:4200");
    }

    @Test
    @DisplayName("invalido: vacia o en blanco NO arranca, desplegado o no, y el mensaje nombra URL_BACKOFFICE")
    void vacia() {
        for (boolean descartable : new boolean[] {DESPLEGADO, DESCARTABLE}) {
            for (String valor : new String[] {null, "", "   "}) {
                assertThatThrownBy(() -> EmisorDeInvitaciones.validarUrlDelBackoffice(descartable, valor))
                        .isInstanceOf(IllegalStateException.class)
                        .hasMessageContaining("URL_BACKOFFICE");
            }
        }
    }

    @Test
    @DisplayName("invalido: una URL que no es http(s) absoluta NO arranca")
    void noEsHttp() {
        for (String valor : new String[] {"backoffice.aportaya.example", "ftp://backoffice", "javascript:alert(1)"}) {
            assertThatThrownBy(() -> EmisorDeInvitaciones.validarUrlDelBackoffice(DESPLEGADO, valor))
                    .hasMessageContaining("http(s) absoluta");
        }
    }

    @Test
    @DisplayName(
            "invalido: localhost, 127.x, [::1] o *.localhost en un entorno desplegado NO arranca, tampoco con el perfil local")
    void localhostFueraDeLocal() {
        for (String valor : new String[] {
            "http://localhost:4200",
            "https://127.0.0.1",
            "http://[::1]:4200/",
            "https://app.localhost",
            "http://u@localhost"
        }) {
            assertThatThrownBy(() -> EmisorDeInvitaciones.validarUrlDelBackoffice(DESPLEGADO, valor))
                    .as(valor)
                    .hasMessageContaining("localhost en un entorno desplegado");
        }
    }

    @Test
    @DisplayName("invalido: http en un entorno desplegado NO arranca: el enlace lleva una credencial de un solo uso")
    void sinCifrar() {
        assertThatThrownBy(() -> EmisorDeInvitaciones.validarUrlDelBackoffice(DESPLEGADO, "http://backoffice.example"))
                .hasMessageContaining("https en un entorno desplegado");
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
