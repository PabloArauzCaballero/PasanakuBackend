package bo.aportaya.notificaciones.infraestructura.push;

import bo.aportaya.notificaciones.dominio.puertos.ProveedorDePush;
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
 * APNs por HTTP/2 con token JWT ES256 (clave .p8, https://developer.apple.com/documentation/usernotifications): la
 * alternativa a FCM para iOS si Pablo elige APNs directo (L2-A3). El JWT se renueva cada 50 min (Apple lo rechaza pasada
 * una hora). La clave de idempotencia va como {@code apns-collapse-id}: un reintento reemplaza al aviso anterior.
 *
 * <p>Respuestas: 200 → entregado; 410 ({@code Unregistered}) o 400 {@code BadDeviceToken} → token invalido; el resto →
 * no disponible. NO VERIFICADO contra APNs real (A4): solo contra un doble HTTP local en {@code chat/}.
 */
public class ProveedorDePushApns implements ProveedorDePush {

    private static final Logger LOG = LoggerFactory.getLogger(ProveedorDePushApns.class);
    private static final ObjectMapper JSON = new ObjectMapper();

    private final HttpClient http;
    private final String urlBase;
    private final String equipo;
    private final String claveId;
    private final String tema;
    private final ClaveFirmante firmante;
    private final Duration tiempoMaximo;
    private final Clock reloj;
    private String jwtVigente;
    private Instant jwtEmitido = Instant.EPOCH;

    public ProveedorDePushApns(
            String urlBase,
            String equipo,
            String claveId,
            String tema,
            String clavePrivadaPem,
            Duration tiempoMaximo,
            Clock reloj) {
        this.http = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_2)
                .connectTimeout(tiempoMaximo)
                .build();
        this.urlBase = urlBase;
        this.equipo = equipo;
        this.claveId = claveId;
        this.tema = tema;
        this.firmante = ClaveFirmante.es256(clavePrivadaPem);
        this.tiempoMaximo = tiempoMaximo;
        this.reloj = reloj;
    }

    @Override
    public Entrega entregar(String token, String claveIdempotencia, AvisoPush aviso) {
        try {
            HttpResponse<String> r = http.send(
                    HttpRequest.newBuilder(URI.create(
                                    urlBase + "/3/device/" + URLEncoder.encode(token, StandardCharsets.UTF_8)))
                            .timeout(tiempoMaximo)
                            .header("authorization", "bearer " + jwt())
                            .header("apns-topic", tema)
                            .header("apns-push-type", "alert")
                            .header("apns-collapse-id", ProveedorDePushFcm.recortar(claveIdempotencia))
                            .POST(HttpRequest.BodyPublishers.ofString(cuerpo(aviso)))
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            if (r.statusCode() == 200) {
                return Entrega.entregado(r.headers().firstValue("apns-id").orElse(null));
            }
            if (r.statusCode() == 410 || (r.statusCode() == 400 && r.body().contains("BadDeviceToken"))) {
                return Entrega.tokenInvalido();
            }
            LOG.info("APNs no acepto el push {}: HTTP {}", claveIdempotencia, r.statusCode());
            return Entrega.noDisponible();
        } catch (IOException | RuntimeException caido) {
            LOG.info(
                    "APNs no respondio para el push {}: {}",
                    claveIdempotencia,
                    caido.getClass().getSimpleName());
            return Entrega.noDisponible();
        } catch (InterruptedException interrumpido) {
            Thread.currentThread().interrupt();
            return Entrega.noDisponible();
        }
    }

    static String cuerpo(AvisoPush aviso) {
        ObjectNode raiz = JSON.createObjectNode();
        raiz.putObject("aps").putObject("alert").put("title", aviso.titulo()).put("body", aviso.cuerpo());
        aviso.datos().forEach(raiz::put);
        return raiz.toString();
    }

    private synchronized String jwt() {
        Instant ahora = reloj.instant();
        if (jwtVigente == null || ahora.isAfter(jwtEmitido.plus(Duration.ofMinutes(50)))) {
            jwtVigente = firmante.jwt(
                    claveId,
                    JSON.createObjectNode()
                            .put("iss", equipo)
                            .put("iat", ahora.getEpochSecond())
                            .toString());
            jwtEmitido = ahora;
        }
        return jwtVigente;
    }
}
