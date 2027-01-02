package bo.aportaya.identidad.infraestructura;

import bo.aportaya.identidad.dominio.AlcanceDeCuenta;
import bo.aportaya.identidad.dominio.puertos.CorreoDeCuenta;
import bo.aportaya.identidad.dominio.puertos.CorreoDeVerificacion;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.env.Environment;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.RestClient;

/** Envio real mediante OAuth 2 y {@code users.messages.send} de Gmail API. */
@Component
@ConditionalOnProperty(name = "aportaya.correo.proveedor", havingValue = "gmail_api")
public class GmailApiCorreoDeVerificacion implements CorreoDeVerificacion, CorreoDeCuenta {

    private final RestClient rest;
    private final String clientId;
    private final String clientSecret;
    private final String refreshToken;
    private final String remitente;
    private final String urlDeEnvio;
    private final String urlDeOauth;

    public GmailApiCorreoDeVerificacion(
            RestClient.Builder constructor,
            Environment entorno,
            @Value("${aportaya.correo.gmail.client-id}") String clientId,
            @Value("${aportaya.correo.gmail.client-secret}") String clientSecret,
            @Value("${aportaya.correo.gmail.refresh-token}") String refreshToken,
            @Value("${aportaya.correo.gmail.from-email}") String remitente,
            @Value("${aportaya.correo.gmail.url-api:https://gmail.googleapis.com}") String urlApi,
            @Value("${aportaya.correo.gmail.url-oauth:https://oauth2.googleapis.com/token}") String urlOauth) {
        boolean dePrueba = ConfiguracionDeCodigoDeCorreo.soloPerfilesDePrueba(entorno.getActiveProfiles());
        this.urlDeEnvio = exigirDeGoogle(urlApi, "gmail.googleapis.com", "url-api", dePrueba)
                + "/gmail/v1/users/me/messages/send";
        this.urlDeOauth = exigirDeGoogle(urlOauth, "oauth2.googleapis.com", "url-oauth", dePrueba);
        this.rest = constructor.build();
        this.clientId = exigir(clientId, "GMAIL_CLIENT_ID");
        this.clientSecret = exigir(clientSecret, "GMAIL_CLIENT_SECRET");
        this.refreshToken = exigir(refreshToken, "GMAIL_REFRESH_TOKEN");
        this.remitente = exigir(remitente, "GMAIL_FROM_EMAIL");
    }

    @Override
    public void enviarCodigo(String destino, String codigo, Duration vigencia) {
        enviar(destino, codigo, vigencia, PlantillaCorreoDeVerificacion.Motivo.VERIFICACION);
    }

    @Override
    public void enviarCodigoDeAcceso(String destino, String codigo, Duration vigencia) {
        enviar(destino, codigo, vigencia, PlantillaCorreoDeVerificacion.Motivo.ACCESO);
    }

    @Override
    public void enviarCodigoParaConfirmar(String destino, String codigo, Duration vigencia, String proposito) {
        enviar(destino, codigo, vigencia, PlantillaCorreoDeVerificacion.Motivo.paraConfirmar(proposito));
    }

    @Override
    public void enviarCodigoDeClaveOlvidada(String destino, String codigo, Duration vigencia) {
        enviar(destino, codigo, vigencia, PlantillaCorreoDeVerificacion.Motivo.CLAVE_OLVIDADA);
    }

    @Override
    public void enviarCodigoDeRecuperacionAsistida(String destino, String codigo, Duration vigencia) {
        enviar(destino, codigo, vigencia, PlantillaCorreoDeVerificacion.Motivo.CORREO_NUEVO);
    }

    @Override
    public void avisarCorreoReemplazado(String anterior) {
        enviarHtml(
                anterior,
                "Tu cuenta de AportaYa se recupero con otro correo",
                """
                <!doctype html><html lang="es"><body style="font-family:Arial,sans-serif;color:#173b35">
                <h1 style="font-size:22px">Tu cuenta se recupero con otro correo</h1>
                <p>Verificamos la identidad de quien lo pidio y desde ahora los avisos van a otra direccion.</p>
                <p>Si no fuiste vos, escribi ya mismo a soporte de AportaYa. Por seguridad, la plata no se puede sacar
                enseguida.</p></body></html>
                """);
    }

    @Override
    public void avisarCorreoCambiado(String anterior) {
        enviarHtml(
                anterior,
                "Cambiaron el correo de tu cuenta de AportaYa",
                """
                <!doctype html><html lang="es"><body style="font-family:Arial,sans-serif;color:#173b35">
                <h1 style="font-size:22px">Tu cuenta ahora usa otro correo</h1>
                <p>Alguien con tu clave lo cambio desde la app. Desde ahora los avisos van a la direccion nueva.</p>
                <p>Si no fuiste vos, escribi ya mismo a soporte de AportaYa. Por seguridad, la plata no se puede sacar
                enseguida.</p></body></html>
                """);
    }

    @Override
    public void enviarInvitacion(String destino, String enlace, AlcanceDeCuenta alcance, Duration vigencia) {
        enviarHtml(
                destino,
                PlantillaCorreoDeInvitacion.asunto(alcance),
                PlantillaCorreoDeInvitacion.html(enlace, alcance, vigencia));
    }

    @Override
    public void enviarInvitacionDeSocio(String destino, String enlace, Duration vigencia) {
        enviarHtml(
                destino,
                PlantillaCorreoDeInvitacion.asuntoDeSocio(),
                PlantillaCorreoDeInvitacion.htmlDeSocio(enlace, vigencia));
    }

    @Override
    public void enviarAvisoDeSocio(String destino, String urlDelPortal) {
        enviarHtml(
                destino,
                PlantillaCorreoDeInvitacion.asuntoDeAviso(),
                PlantillaCorreoDeInvitacion.htmlDeAviso(urlDelPortal));
    }

    private void enviar(String destino, String codigo, Duration vigencia, PlantillaCorreoDeVerificacion.Motivo motivo) {
        enviarHtml(
                destino,
                PlantillaCorreoDeVerificacion.asunto(motivo),
                PlantillaCorreoDeVerificacion.html(codigo, vigencia, motivo));
    }

    private void enviarHtml(String destino, String asuntoPlano, String html) {
        var formulario = new LinkedMultiValueMap<String, String>();
        formulario.add("client_id", clientId);
        formulario.add("client_secret", clientSecret);
        formulario.add("refresh_token", refreshToken);
        formulario.add("grant_type", "refresh_token");

        @SuppressWarnings("unchecked")
        Map<String, Object> token = rest.post()
                .uri(urlDeOauth)
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(formulario)
                .retrieve()
                .body(Map.class);
        String acceso = token == null ? null : String.valueOf(token.get("access_token"));
        if (acceso == null || acceso.isBlank() || "null".equals(acceso)) {
            throw new IllegalStateException("Gmail no devolvio un access_token");
        }

        String asunto = Base64.getEncoder().encodeToString(asuntoPlano.getBytes(StandardCharsets.UTF_8));
        String cuerpo = Base64.getMimeEncoder(76, "\r\n".getBytes(StandardCharsets.US_ASCII))
                .encodeToString(html.getBytes(StandardCharsets.UTF_8));
        String mime = "From: AportaYa <" + remitente + ">\r\n"
                + "To: " + destino + "\r\n"
                + "Subject: =?UTF-8?B?" + asunto + "?=\r\n"
                + "MIME-Version: 1.0\r\n"
                + "Content-Type: text/html; charset=UTF-8\r\n"
                + "Content-Transfer-Encoding: base64\r\n\r\n"
                + cuerpo;
        String raw = Base64.getUrlEncoder().withoutPadding().encodeToString(mime.getBytes(StandardCharsets.UTF_8));

        rest.post()
                .uri(urlDeEnvio)
                .headers(h -> h.setBearerAuth(acceso))
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("raw", raw))
                .retrieve()
                .toBodilessEntity();
    }

    /**
     * El secreto de OAuth y el codigo viajan a estas direcciones: fuera de los perfiles de prueba solo se admite
     * HTTPS contra el host oficial. El mensaje no repite el valor, que puede traer credenciales.
     */
    private static String exigirDeGoogle(String url, String host, String propiedad, boolean dePrueba) {
        if (dePrueba) {
            return url;
        }
        URI uri = URI.create(url);
        if (!"https".equals(uri.getScheme())
                || !host.equals(uri.getHost())
                || uri.getRawUserInfo() != null
                || uri.getPort() != -1) {
            throw new IllegalStateException(
                    "aportaya.correo.gmail." + propiedad + " solo admite https://" + host + " fuera de pruebas");
        }
        return url;
    }

    private static String exigir(String valor, String variable) {
        if (valor == null || valor.isBlank()) {
            throw new IllegalStateException(variable + " es obligatoria cuando el proveedor es gmail_api");
        }
        return valor;
    }
}
