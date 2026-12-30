package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.ExpectedCount.once;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import bo.aportaya.identidad.infraestructura.GmailApiCorreoDeVerificacion;
import java.time.Duration;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

/** Comprueba el intercambio OAuth, el envio Gmail y el MIME HTML que recibe la persona. */
class GmailApiCorreoDeVerificacionTest {

    private static final String API = "https://gmail.googleapis.com";
    private static final String OAUTH = "https://oauth2.googleapis.com/token";

    @Test
    @DisplayName("renueva OAuth y envia por Gmail API el codigo dentro del HTML animado")
    void enviaMensajeRealDeGmail() {
        RestClient.Builder constructor = RestClient.builder();
        MockRestServiceServer servidor =
                MockRestServiceServer.bindTo(constructor).build();
        servidor.expect(once(), requestTo("https://oauth2.googleapis.com/token"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("grant_type=refresh_token")))
                .andRespond(withSuccess("{\"access_token\":\"acceso-prueba\"}", MediaType.APPLICATION_JSON));
        servidor.expect(once(), requestTo("https://gmail.googleapis.com/gmail/v1/users/me/messages/send"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "Bearer acceso-prueba"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("\"raw\":")))
                .andRespond(withSuccess("{\"id\":\"mensaje-1\"}", MediaType.APPLICATION_JSON));

        var gmail = new GmailApiCorreoDeVerificacion(
                constructor,
                new MockEnvironment(),
                "cliente",
                "secreto",
                "refresco",
                "cuentas@aportaya.bo",
                "https://gmail.googleapis.com",
                "https://oauth2.googleapis.com/token");
        gmail.enviarCodigo("ana@example.com", "482019", Duration.ofMinutes(10));

        servidor.verify();
    }

    @Test
    @DisplayName("el HTML muestra seis celdas, vigencia y animacion con fallback estatico")
    void plantilla() {
        String html = bo.aportaya.identidad.infraestructura.PlantillaCorreoDeVerificacion.html(
                "482019", Duration.ofMinutes(10));

        assertThat(html)
                .contains(
                        "482019".chars().mapToObj(c -> ">" + (char) c + "</td>").toArray(String[]::new))
                .contains("@keyframes flip", "10 minutos", "Nunca compartas este codigo")
                .doesNotContain("script");
        assertThat(Pattern.compile("class=\\\"digit\\\"").matcher(html).results())
                .hasSize(6);
    }

    @Test
    @DisplayName("el correo de acceso dice que es para entrar, no para confirmar el correo")
    void plantillaDeAcceso() {
        var acceso = bo.aportaya.identidad.infraestructura.PlantillaCorreoDeVerificacion.Motivo.ACCESO;
        String html = bo.aportaya.identidad.infraestructura.PlantillaCorreoDeVerificacion.html(
                "482019", Duration.ofMinutes(5), acceso);

        assertThat(html)
                .contains("iniciar sesion", "5 minutos", "Nunca compartas este codigo")
                .doesNotContain("confirmar que este correo te pertenece", "se inicio un registro", "{{");
        assertThat(bo.aportaya.identidad.infraestructura.PlantillaCorreoDeVerificacion.asunto(acceso))
                .isEqualTo("Tu codigo para entrar a AportaYa");
    }

    @Test
    @DisplayName("el correo del alta conserva su texto de siempre")
    void plantillaDeVerificacionSinCambios() {
        String html = bo.aportaya.identidad.infraestructura.PlantillaCorreoDeVerificacion.html(
                "482019", Duration.ofMinutes(10));

        assertThat(html)
                .contains("confirmar que este correo te pertenece", "se inicio un registro")
                .doesNotContain("iniciar sesion", "{{");
    }

    @Test
    @DisplayName("el codigo de acceso sale por Gmail API con el asunto de acceso")
    void enviaCodigoDeAcceso() {
        RestClient.Builder constructor = RestClient.builder();
        MockRestServiceServer servidor =
                MockRestServiceServer.bindTo(constructor).build();
        servidor.expect(once(), requestTo("https://oauth2.googleapis.com/token"))
                .andRespond(withSuccess("{\"access_token\":\"acceso-prueba\"}", MediaType.APPLICATION_JSON));
        servidor.expect(once(), requestTo("https://gmail.googleapis.com/gmail/v1/users/me/messages/send"))
                .andExpect(header("Authorization", "Bearer acceso-prueba"))
                .andRespond(withSuccess("{\"id\":\"mensaje-2\"}", MediaType.APPLICATION_JSON));

        var gmail = new GmailApiCorreoDeVerificacion(
                constructor,
                new MockEnvironment(),
                "cliente",
                "secreto",
                "refresco",
                "cuentas@aportaya.bo",
                "https://gmail.googleapis.com",
                "https://oauth2.googleapis.com/token");
        gmail.enviarCodigoDeAcceso("ana@example.com", "482019", Duration.ofMinutes(5));

        servidor.verify();
    }

    @Test
    @DisplayName("fuera de pruebas solo se admiten los hosts oficiales de Google")
    void rechazaOtroServidor() {
        var ajenas = new String[][] {
            {"https://otro.example", OAUTH},
            {API, "https://otro.example/token"},
            {"http://gmail.googleapis.com", OAUTH},
            {"https://gmail.googleapis.com.otro.example", OAUTH},
            {"https://gmail.googleapis.com@otro.example", OAUTH},
            {API, "https://oauth2.googleapis.com:8443/token"},
            {"gmail.googleapis.com", OAUTH},
        };
        for (String perfil : new String[] {"", "production", "production,test"}) {
            for (String[] par : ajenas) {
                assertThatThrownBy(() -> conUrls(perfil, par[0], par[1]))
                        .as("perfil «%s», %s y %s", perfil, par[0], par[1])
                        .isInstanceOf(IllegalStateException.class)
                        .hasMessageContaining("fuera de pruebas")
                        .hasMessageNotContaining("otro.example");
            }
        }
        assertThatCode(() -> conUrls("production", API, OAUTH)).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("con perfil de prueba se puede apuntar a un doble local")
    void admiteDobleEnPruebas() {
        assertThatCode(() -> conUrls("test", "http://localhost:9999", "http://localhost:9999/token"))
                .doesNotThrowAnyException();
    }

    private static void conUrls(String perfiles, String urlApi, String urlOauth) {
        var entorno = new MockEnvironment();
        if (!perfiles.isEmpty()) {
            entorno.setActiveProfiles(perfiles.split(","));
        }
        new GmailApiCorreoDeVerificacion(
                RestClient.builder(),
                entorno,
                "cliente",
                "secreto",
                "refresco",
                "cuentas@aportaya.bo",
                urlApi,
                urlOauth);
    }
}
