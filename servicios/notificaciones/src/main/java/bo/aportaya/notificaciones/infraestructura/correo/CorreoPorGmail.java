package bo.aportaya.notificaciones.infraestructura.correo;

import bo.aportaya.notificaciones.aplicacion.CU83DespacharLote.AdaptadorMensajeria.Resultado;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Real e-mail delivery through the Gmail API (L4, 2026-12-12): OAuth 2 refresh token → {@code access_token} (cached
 * until one minute before it expires) → {@code POST /gmail/v1/users/me/messages/send} with the RFC 2822 message
 * base64url-encoded in {@code raw}. Same OAuth client and variables as identidad's {@code GmailApiCorreoDeVerificacion}
 * ({@code GMAIL_CLIENT_ID}, {@code GMAIL_CLIENT_SECRET}, {@code GMAIL_REFRESH_TOKEN}, {@code GMAIL_FROM_EMAIL}); the
 * {@code gmail.send} scope is enough for {@code messages.send}.
 *
 * <p>Verified against the official docs on 2026-12-12: {@code users.messages/send} reference, the "Sending email" guide
 * (raw = base64url of an RFC 2822 message), the quota page and "Resolve errors" (401 authError, 403
 * rateLimitExceeded/userRateLimitExceeded, 429 mail-sending limits, 5xx backendError).
 *
 * <p><b>Gmail has no idempotency key</b> (CU-83 R9-11, ambiguity A1 of the L4 plan). The envio key becomes a
 * deterministic {@code Message-ID}: the same envio always carries the same id, so a mailbox that deduplicates by
 * Message-ID drops a retry. It is a mitigation, not a provider guarantee: a {@code TIEMPO_AGOTADO} whose first call
 * actually went through can still produce a duplicate. Declared residual risk.
 *
 * <p>Never logs the recipient, the subject or the body (rule 90.2.1): only HTTP status codes and exception types.
 */
public class CorreoPorGmail {

    /** Stable error codes that CU-83 stores in {@code envio_notificacion.codigo_error} (VARCHAR(40)). */
    static final String CREDENCIAL_RECHAZADA = "CREDENCIAL_RECHAZADA";

    public static final String CUOTA_AGOTADA = "CUOTA_AGOTADA";
    static final String MENSAJE_RECHAZADO = "MENSAJE_RECHAZADO";
    static final String DESTINATARIO_INVALIDO = "DESTINATARIO_INVALIDO";
    static final String PROVEEDOR_NO_DISPONIBLE = "PROVEEDOR_NO_DISPONIBLE";

    private static final Logger LOG = LoggerFactory.getLogger(CorreoPorGmail.class);
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String ASUNTO_POR_OMISION = "AportaYa";

    private final HttpClient http;
    private final URI envio;
    private final URI oauth;
    private final String clientId;
    private final String clientSecret;
    private final String refreshToken;
    private final String remitente;
    private final String dominioDelRemitente;
    private final Duration tiempoMaximo;
    private final Clock reloj;
    private String accesoVigente;
    private Instant accesoVence = Instant.EPOCH;

    public CorreoPorGmail(
            String urlApi,
            String urlOauth,
            String clientId,
            String clientSecret,
            String refreshToken,
            String remitente,
            Duration tiempoMaximo,
            Clock reloj) {
        this.http = HttpClient.newBuilder().connectTimeout(tiempoMaximo).build();
        this.envio = URI.create(sinBarraFinal(urlApi) + "/gmail/v1/users/me/messages/send");
        this.oauth = URI.create(urlOauth);
        this.clientId = clientId;
        this.clientSecret = clientSecret;
        this.refreshToken = refreshToken;
        if (!esDireccionSegura(remitente)) {
            throw new IllegalStateException("GMAIL_FROM_EMAIL no es una direccion de correo valida");
        }
        this.remitente = remitente;
        this.dominioDelRemitente = remitente.substring(remitente.indexOf('@') + 1);
        this.tiempoMaximo = tiempoMaximo;
        this.reloj = reloj;
    }

    /**
     * Sends one e-mail. Never throws: every failure is a not-accepted {@link Resultado} with a stable code, so CU-83
     * reschedules it (same key) up to its cap and then dead-letters it.
     */
    public Resultado enviar(String destinatario, String asunto, String contenido, String claveIdempotencia) {
        if (!esDireccionSegura(destinatario)) {
            // A CR/LF in the address would let data inject headers into the message: rejected, never sent.
            return new Resultado(false, null, DESTINATARIO_INVALIDO);
        }
        String acceso;
        try {
            acceso = acceso();
        } catch (CredencialRechazada rechazo) {
            LOG.warn("Gmail OAuth rechazo la credencial: HTTP {}", rechazo.estado);
            return new Resultado(false, null, CREDENCIAL_RECHAZADA);
        } catch (IOException | RuntimeException caido) {
            LOG.info("Gmail OAuth no respondio: {}", caido.getClass().getSimpleName());
            return new Resultado(false, null, PROVEEDOR_NO_DISPONIBLE);
        } catch (InterruptedException interrumpido) {
            Thread.currentThread().interrupt();
            return new Resultado(false, null, PROVEEDOR_NO_DISPONIBLE);
        }
        try {
            String raw = Base64.getUrlEncoder()
                    .withoutPadding()
                    .encodeToString(mime(destinatario, asunto, contenido, claveIdempotencia)
                            .getBytes(StandardCharsets.UTF_8));
            HttpResponse<String> r = http.send(
                    HttpRequest.newBuilder(envio)
                            .timeout(tiempoMaximo)
                            .header("Authorization", "Bearer " + acceso)
                            .header("Content-Type", "application/json; charset=UTF-8")
                            .POST(HttpRequest.BodyPublishers.ofString(
                                    JSON.createObjectNode().put("raw", raw).toString()))
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            return interpretar(r.statusCode(), r.body());
        } catch (IOException | RuntimeException caido) {
            LOG.info("Gmail no respondio: {}", caido.getClass().getSimpleName());
            return new Resultado(false, null, PROVEEDOR_NO_DISPONIBLE);
        } catch (InterruptedException interrumpido) {
            Thread.currentThread().interrupt();
            return new Resultado(false, null, PROVEEDOR_NO_DISPONIBLE);
        }
    }

    private Resultado interpretar(int estado, String cuerpo) throws IOException {
        if (estado == 200) {
            String id = JSON.readTree(cuerpo).path("id").asText(null);
            return id == null || id.isBlank()
                    ? new Resultado(false, null, PROVEEDOR_NO_DISPONIBLE)
                    : new Resultado(true, id, null);
        }
        if (estado == 401) {
            // Expired or revoked access token: forget it so the next attempt refreshes.
            olvidarAcceso();
            LOG.warn("Gmail rechazo el access token: HTTP 401");
            return new Resultado(false, null, CREDENCIAL_RECHAZADA);
        }
        if (estado == 429
                || (estado == 403 && cuerpo != null && cuerpo.contains("ateLimitExceeded"))
                || (estado == 403 && cuerpo != null && cuerpo.contains("dailyLimitExceeded"))) {
            LOG.warn("Gmail limito el envio por cuota: HTTP {}", estado);
            return new Resultado(false, null, CUOTA_AGOTADA);
        }
        if (estado >= 500) {
            LOG.info("Gmail no disponible: HTTP {}", estado);
            return new Resultado(false, null, PROVEEDOR_NO_DISPONIBLE);
        }
        LOG.warn("Gmail rechazo el mensaje: HTTP {}", estado);
        return new Resultado(false, null, MENSAJE_RECHAZADO);
    }

    /** The RFC 2822 message: plain text (templates are plain text), UTF-8, base64 transfer encoding. */
    String mime(String destinatario, String asunto, String contenido, String claveIdempotencia) {
        String titulo = asunto == null || asunto.isBlank() ? ASUNTO_POR_OMISION : asunto;
        String asuntoCodificado = Base64.getEncoder().encodeToString(titulo.getBytes(StandardCharsets.UTF_8));
        String cuerpo = Base64.getMimeEncoder(76, "\r\n".getBytes(StandardCharsets.US_ASCII))
                .encodeToString((contenido == null ? "" : contenido).getBytes(StandardCharsets.UTF_8));
        return "From: AportaYa <" + remitente + ">\r\n"
                + "To: " + destinatario + "\r\n"
                + "Subject: =?UTF-8?B?" + asuntoCodificado + "?=\r\n"
                + "Message-ID: " + idDelMensaje(claveIdempotencia) + "\r\n"
                + "MIME-Version: 1.0\r\n"
                + "Content-Type: text/plain; charset=UTF-8\r\n"
                + "Content-Transfer-Encoding: base64\r\n\r\n"
                + cuerpo;
    }

    /** Deterministic per envio key, opaque (a hash: the key itself never travels in a header). */
    String idDelMensaje(String claveIdempotencia) {
        try {
            byte[] huella =
                    MessageDigest.getInstance("SHA-256").digest(claveIdempotencia.getBytes(StandardCharsets.UTF_8));
            return "<" + HexFormat.of().formatHex(huella, 0, 20) + "@" + dominioDelRemitente + ">";
        } catch (NoSuchAlgorithmException imposible) {
            throw new IllegalStateException(imposible);
        }
    }

    private synchronized void olvidarAcceso() {
        accesoVigente = null;
        accesoVence = Instant.EPOCH;
    }

    private synchronized String acceso() throws IOException, InterruptedException {
        Instant ahora = reloj.instant();
        if (accesoVigente != null && ahora.isBefore(accesoVence.minusSeconds(60))) {
            return accesoVigente;
        }
        String formulario = "client_id=" + codificar(clientId)
                + "&client_secret=" + codificar(clientSecret)
                + "&refresh_token=" + codificar(refreshToken)
                + "&grant_type=refresh_token";
        HttpResponse<String> r = http.send(
                HttpRequest.newBuilder(oauth)
                        .timeout(tiempoMaximo)
                        .header("Content-Type", "application/x-www-form-urlencoded")
                        .POST(HttpRequest.BodyPublishers.ofString(formulario))
                        .build(),
                HttpResponse.BodyHandlers.ofString());
        if (r.statusCode() == 400 || r.statusCode() == 401) {
            // invalid_grant / invalid_client: the refresh token or the client is wrong or revoked.
            throw new CredencialRechazada(r.statusCode());
        }
        if (r.statusCode() != 200) {
            throw new IOException("OAuth de Gmail respondio " + r.statusCode());
        }
        JsonNode token = JSON.readTree(r.body());
        String nuevo = token.path("access_token").asText("");
        if (nuevo.isBlank()) {
            throw new IOException("OAuth de Gmail no devolvio access_token");
        }
        accesoVigente = nuevo;
        accesoVence = ahora.plusSeconds(token.path("expires_in").asLong(3600));
        return accesoVigente;
    }

    /** A plain address with no characters that could break the header block. */
    static boolean esDireccionSegura(String direccion) {
        return direccion != null && direccion.matches("[^\\s<>\"(),;:@\\\\]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}");
    }

    private static String codificar(String valor) {
        return URLEncoder.encode(valor, StandardCharsets.UTF_8);
    }

    private static String sinBarraFinal(String url) {
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }

    /** OAuth answered that the credential itself is wrong: retrying with it will not help until someone fixes it. */
    private static final class CredencialRechazada extends IOException {
        private final int estado;

        CredencialRechazada(int estado) {
            super("credencial rechazada");
            this.estado = estado;
        }
    }
}
