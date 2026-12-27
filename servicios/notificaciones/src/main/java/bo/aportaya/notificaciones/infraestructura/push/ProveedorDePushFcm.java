package bo.aportaya.notificaciones.infraestructura.push;

import bo.aportaya.notificaciones.dominio.puertos.ProveedorDePush;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * FCM HTTP v1 (https://firebase.google.com/docs/cloud-messaging/send-message): cuenta de servicio → JWT RS256 →
 * {@code access_token} OAuth2 (cacheado hasta 1 min antes de vencer) → {@code messages:send}. Entrega a Android y a iOS
 * con el token de FCM (ambiguedad L2-A3).
 *
 * <p>FCM no deduplica por clave de idempotencia (requisito de CU-83): la clave va como {@code collapse_key} (Android) y
 * {@code apns-collapse-id} (iOS), asi un reintento REEMPLAZA al aviso anterior en el dispositivo en vez de sumarse.
 * Residuo declarado en el REPORTE L2. NO VERIFICADO contra FCM real (A4, DECISION_REQUIRED de Pablo): solo contra un
 * doble HTTP local en {@code chat/}.
 *
 * <p>Respuestas: 200 → entregado; 404 ({@code UNREGISTERED}) o 400 que nombra el token → token invalido; el resto
 * segun {@link FallaDePush}, para que CU-83 reintente con tope. Un aviso con vencimiento lleva {@code ttl} (Android) y
 * {@code apns-expiration} (iOS): pasada esa hora Firebase lo descarta en vez de guardarlo cuatro semanas.
 */
public class ProveedorDePushFcm implements ProveedorDePush {

    static final String ALCANCE = "https://www.googleapis.com/auth/firebase.messaging";
    private static final Logger LOG = LoggerFactory.getLogger(ProveedorDePushFcm.class);
    private static final ObjectMapper JSON = new ObjectMapper();

    private final HttpClient http;
    private final URI envio;
    private final URI oauth;
    private final String cuenta;
    private final ClaveFirmante firmante;
    private final Duration tiempoMaximo;
    private final Clock reloj;
    private String accesoVigente;
    private Instant accesoVence = Instant.EPOCH;

    public ProveedorDePushFcm(
            String urlBase,
            String urlOauth,
            String proyecto,
            String cuenta,
            String clavePrivadaPem,
            Duration tiempoMaximo,
            Clock reloj) {
        this.http = HttpClient.newBuilder().connectTimeout(tiempoMaximo).build();
        this.envio = URI.create(urlBase + "/v1/projects/" + proyecto + "/messages:send");
        this.oauth = URI.create(urlOauth);
        this.cuenta = cuenta;
        this.firmante = ClaveFirmante.rs256(clavePrivadaPem);
        this.tiempoMaximo = tiempoMaximo;
        this.reloj = reloj;
    }

    @Override
    public Entrega entregar(String token, String claveIdempotencia, AvisoPush aviso) {
        HttpRequest pedido;
        try {
            pedido = HttpRequest.newBuilder(envio)
                    .timeout(tiempoMaximo)
                    .header("Authorization", "Bearer " + acceso())
                    .header("Content-Type", "application/json; charset=UTF-8")
                    .POST(HttpRequest.BodyPublishers.ofString(cuerpo(token, claveIdempotencia, aviso, reloj.instant())))
                    .build();
        } catch (IOException | RuntimeException sinAcceso) {
            LOG.info("FCM no dio acceso: {}", sinAcceso.getClass().getSimpleName());
            return Entrega.noDisponible();
        } catch (InterruptedException interrumpido) {
            Thread.currentThread().interrupt();
            return Entrega.noDisponible();
        }
        try {
            HttpResponse<String> r = http.send(pedido, HttpResponse.BodyHandlers.ofString());
            if (r.statusCode() == 200) {
                return Entrega.entregado(JSON.readTree(r.body()).path("name").asText(null));
            }
            if (r.statusCode() == 404 || (r.statusCode() == 400 && r.body().contains("registration token"))) {
                return Entrega.tokenInvalido();
            }
            LOG.info("FCM no acepto el push: HTTP {}", r.statusCode());
            return FallaDePush.porEstado(r.statusCode());
        } catch (IOException | RuntimeException caido) {
            LOG.info("FCM no respondio: {}", caido.getClass().getSimpleName());
            return FallaDePush.porExcepcion(caido);
        } catch (InterruptedException interrumpido) {
            Thread.currentThread().interrupt();
            return Entrega.sinRespuesta();
        }
    }

    static String cuerpo(String token, String clave, AvisoPush aviso, Instant ahora) {
        ObjectNode mensaje = JSON.createObjectNode();
        mensaje.put("token", token);
        mensaje.putObject("notification").put("title", aviso.titulo()).put("body", aviso.cuerpo());
        ObjectNode datos = mensaje.putObject("data");
        aviso.datos().forEach(datos::put);
        ObjectNode android = mensaje.putObject("android").put("collapse_key", clave);
        ObjectNode ios = mensaje.putObject("apns").putObject("headers").put("apns-collapse-id", recortar(clave));
        aviso.vence().ifPresent(hora -> {
            long segundos = Math.max(0, Duration.between(ahora, hora).toSeconds());
            android.put("ttl", segundos + "s");
            ios.put("apns-expiration", Long.toString(hora.getEpochSecond()));
        });
        ObjectNode raiz = JSON.createObjectNode();
        raiz.set("message", mensaje);
        return raiz.toString();
    }

    static String recortar(String clave) {
        return clave.length() <= 64 ? clave : clave.substring(0, 64);
    }

    private synchronized String acceso() throws IOException, InterruptedException {
        Instant ahora = reloj.instant();
        if (accesoVigente != null && ahora.isBefore(accesoVence.minusSeconds(60))) {
            return accesoVigente;
        }
        long iat = ahora.getEpochSecond();
        String afirmacion = firmante.jwt(
                null,
                JSON.createObjectNode()
                        .put("iss", cuenta)
                        .put("scope", ALCANCE)
                        .put("aud", oauth.toString())
                        .put("iat", iat)
                        .put("exp", iat + 3600)
                        .toString());
        HttpResponse<String> r = http.send(
                HttpRequest.newBuilder(oauth)
                        .timeout(tiempoMaximo)
                        .header("Content-Type", "application/x-www-form-urlencoded")
                        .POST(HttpRequest.BodyPublishers.ofString("grant_type="
                                + URLEncoder.encode(
                                        "urn:ietf:params:oauth:grant-type:jwt-bearer", StandardCharsets.UTF_8)
                                + "&assertion=" + afirmacion))
                        .build(),
                HttpResponse.BodyHandlers.ofString());
        if (r.statusCode() != 200) {
            throw new IOException("OAuth de FCM respondio " + r.statusCode());
        }
        JsonNode token = JSON.readTree(r.body());
        accesoVigente = token.path("access_token").asText();
        accesoVence = ahora.plusSeconds(token.path("expires_in").asLong(3600));
        return accesoVigente;
    }
}
