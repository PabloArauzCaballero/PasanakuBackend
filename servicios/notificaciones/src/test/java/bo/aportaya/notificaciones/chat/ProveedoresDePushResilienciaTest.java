package bo.aportaya.notificaciones.chat;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.notificaciones.dominio.puertos.ProveedorDePush;
import bo.aportaya.notificaciones.dominio.puertos.ProveedorDePush.AvisoPush;
import bo.aportaya.notificaciones.dominio.puertos.ProveedorDePush.Estado;
import bo.aportaya.notificaciones.infraestructura.push.ProveedorDePushApns;
import bo.aportaya.notificaciones.infraestructura.push.ProveedorDePushFcm;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.ECGenParameterSpec;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Los adaptadores REALES de FCM HTTP v1 y APNs contra un DOBLE HTTP local (regla 65: los proyectos de Pablo no existen,
 * A4). Tres niveles por proveedor: entregado; token invalido (404 UNREGISTERED / 410 Unregistered, 400 BadDeviceToken);
 * no disponible (503 y tiempo agotado). Se verifica ademas lo que el adaptador manda: la firma del JWT con la clave
 * publica, la clave de idempotencia como collapse id y que el cuerpo no lleve nada mas que el texto fijo. Claves
 * generadas en la prueba; nada real.
 */
class ProveedoresDePushResilienciaTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final AvisoPush AVISO =
            new AvisoPush("AportaYa", "Tenés una novedad en la app.", Map.of("ruta", "/conversaciones"));
    private static final Duration TIEMPO = Duration.ofSeconds(1);

    private HttpServer servidor;
    private final List<String> autorizaciones = new CopyOnWriteArrayList<>();
    private final List<JsonNode> cuerpos = new CopyOnWriteArrayList<>();
    private final List<Map<String, String>> cabeceras = new CopyOnWriteArrayList<>();

    @AfterEach
    void bajar() {
        if (servidor != null) {
            servidor.stop(0);
        }
    }

    private String base() {
        return "http://127.0.0.1:" + servidor.getAddress().getPort();
    }

    private static void responder(HttpExchange e, int estado, String cuerpo, Map<String, String> extra)
            throws IOException {
        extra.forEach((k, v) -> e.getResponseHeaders().add(k, v));
        byte[] b = cuerpo.getBytes(StandardCharsets.UTF_8);
        e.sendResponseHeaders(estado, b.length);
        e.getResponseBody().write(b);
        e.close();
    }

    /** La clave EFIMERA de la prueba en PKCS#8 base64 (el adaptador acepta el PEM con o sin cabeceras). */
    private static String pem(KeyPair par) {
        return Base64.getMimeEncoder().encodeToString(par.getPrivate().getEncoded());
    }

    private static boolean firmaValida(String jwt, PublicKey publica, String algoritmo) throws Exception {
        String[] partes = jwt.split("\\.");
        Signature s = Signature.getInstance(algoritmo);
        s.initVerify(publica);
        s.update((partes[0] + "." + partes[1]).getBytes(StandardCharsets.US_ASCII));
        return s.verify(Base64.getUrlDecoder().decode(partes[2]));
    }

    private static JsonNode reclamos(String jwt) throws IOException {
        return JSON.readTree(Base64.getUrlDecoder().decode(jwt.split("\\.")[1]));
    }

    // ---------------------------------------------------------------- FCM

    private ProveedorDePushFcm fcm(KeyPair par) throws IOException {
        servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        servidor.createContext("/token", e -> {
            String cuerpo = new String(e.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            autorizaciones.add(URLDecoder.decode(cuerpo.replaceAll(".*assertion=", ""), StandardCharsets.UTF_8));
            responder(e, 200, "{\"access_token\":\"acceso-de-prueba\",\"expires_in\":3600}", Map.of());
        });
        servidor.createContext("/v1/projects/proyecto-sintetico/messages:send", e -> {
            cabeceras.add(Map.of("authorization", e.getRequestHeaders().getFirst("Authorization")));
            JsonNode cuerpo = JSON.readTree(e.getRequestBody().readAllBytes());
            cuerpos.add(cuerpo);
            switch (cuerpo.path("message").path("token").asText()) {
                case "tok-ok" -> responder(e, 200, "{\"name\":\"projects/proyecto-sintetico/messages/1\"}", Map.of());
                case "tok-muerto" ->
                    responder(
                            e,
                            404,
                            "{\"error\":{\"status\":\"NOT_FOUND\",\"details\":[{\"errorCode\":\"UNREGISTERED\"}]}}",
                            Map.of());
                case "tok-lento" -> {
                    try {
                        Thread.sleep(3_000);
                    } catch (InterruptedException ignorado) {
                        Thread.currentThread().interrupt();
                    }
                    responder(e, 200, "{}", Map.of());
                }
                default -> responder(e, 503, "{\"error\":{\"status\":\"UNAVAILABLE\"}}", Map.of());
            }
        });
        servidor.start();
        return new ProveedorDePushFcm(
                base(),
                base() + "/token",
                "proyecto-sintetico",
                "cuenta@proyecto-sintetico.test",
                pem(par),
                TIEMPO,
                Clock.systemUTC());
    }

    @Test
    @DisplayName("FCM · entregado: 200 con el nombre del mensaje, JWT RS256 valido y la clave como collapse_key")
    void fcmEntregado() throws Exception {
        KeyPair par = KeyPairGenerator.getInstance("RSA").generateKeyPair();
        var entrega = fcm(par).entregar("tok-ok", "clave-1", AVISO);

        assertThat(entrega.estado()).isEqualTo(Estado.ENTREGADO);
        assertThat(entrega.idExterno()).isEqualTo("projects/proyecto-sintetico/messages/1");
        assertThat(firmaValida(autorizaciones.get(0), par.getPublic(), "SHA256withRSA"))
                .isTrue();
        assertThat(reclamos(autorizaciones.get(0)).path("scope").asText())
                .isEqualTo("https://www.googleapis.com/auth/firebase.messaging");
        assertThat(cabeceras.get(0).get("authorization")).isEqualTo("Bearer acceso-de-prueba");
        JsonNode m = cuerpos.get(0).path("message");
        assertThat(m.path("android").path("collapse_key").asText()).isEqualTo("clave-1");
        assertThat(m.path("apns").path("headers").path("apns-collapse-id").asText())
                .isEqualTo("clave-1");
        assertThat(m.path("notification").path("body").asText()).isEqualTo("Tenés una novedad en la app.");
    }

    @Test
    @DisplayName("FCM · token invalido: 404 UNREGISTERED → TOKEN_INVALIDO; el acceso OAuth se reusa")
    void fcmTokenInvalido() throws Exception {
        var proveedor = fcm(KeyPairGenerator.getInstance("RSA").generateKeyPair());
        assertThat(proveedor.entregar("tok-muerto", "clave-2", AVISO).estado()).isEqualTo(Estado.TOKEN_INVALIDO);
        assertThat(proveedor.entregar("tok-ok", "clave-3", AVISO).estado()).isEqualTo(Estado.ENTREGADO);
        assertThat(autorizaciones).hasSize(1);
    }

    @Test
    @DisplayName(
            "FCM · 503 → CON_ERROR; tiempo agotado → SIN_RESPUESTA (pudo haber salido); sin conexion → NO_DISPONIBLE")
    void fcmNoDisponible() throws Exception {
        var proveedor = fcm(KeyPairGenerator.getInstance("RSA").generateKeyPair());
        assertThat(proveedor.entregar("tok-caido", "clave-4", AVISO).estado()).isEqualTo(Estado.CON_ERROR);
        assertThat(proveedor.entregar("tok-lento", "clave-5", AVISO).estado()).isEqualTo(Estado.SIN_RESPUESTA);
        servidor.stop(0);
        servidor = null;
        assertThat(proveedor.entregar("tok-ok", "clave-11", AVISO).estado()).isEqualTo(Estado.NO_DISPONIBLE);
    }

    @Test
    @DisplayName("FCM · vencimiento: el comercial lleva ttl y apns-expiration; el de dinero no lleva ninguno")
    void fcmVencimiento() throws Exception {
        var proveedor = fcm(KeyPairGenerator.getInstance("RSA").generateKeyPair());
        Instant vence = Instant.now().plusSeconds(300);
        proveedor.entregar("tok-ok", "clave-12", new AvisoPush("T", "C", Map.of(), Optional.of(vence)));
        proveedor.entregar("tok-ok", "clave-13", AVISO);
        proveedor.entregar(
                "tok-ok", "clave-14", new AvisoPush("T", "C", Map.of(), Optional.of(vence.minusSeconds(900))));

        JsonNode comercial = cuerpos.get(0).path("message");
        String ttl = comercial.path("android").path("ttl").asText();
        assertThat(ttl).matches("\\d+s");
        assertThat(Integer.parseInt(ttl.replace("s", ""))).isBetween(290, 300);
        assertThat(comercial
                        .path("apns")
                        .path("headers")
                        .path("apns-expiration")
                        .asText())
                .isEqualTo(Long.toString(vence.getEpochSecond()));
        JsonNode dinero = cuerpos.get(1).path("message");
        assertThat(dinero.path("android").has("ttl")).isFalse();
        assertThat(dinero.path("apns").path("headers").has("apns-expiration")).isFalse();
        assertThat(cuerpos.get(2).path("message").path("android").path("ttl").asText())
                .as("ya vencido: ahora o nunca")
                .isEqualTo("0s");
    }

    // ---------------------------------------------------------------- APNs

    private ProveedorDePushApns apns(KeyPair par) throws IOException {
        servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        servidor.createContext("/3/device/", e -> {
            cabeceras.add(Map.of(
                    "authorization", e.getRequestHeaders().getFirst("authorization"),
                    "apns-topic", e.getRequestHeaders().getFirst("apns-topic"),
                    "apns-collapse-id", e.getRequestHeaders().getFirst("apns-collapse-id"),
                    "apns-push-type", e.getRequestHeaders().getFirst("apns-push-type"),
                    "apns-expiration", String.valueOf(e.getRequestHeaders().getFirst("apns-expiration"))));
            cuerpos.add(JSON.readTree(e.getRequestBody().readAllBytes()));
            String token = e.getRequestURI().getPath().substring("/3/device/".length());
            switch (token) {
                case "tok-ok" -> responder(e, 200, "", Map.of("apns-id", "11111111-1111-4111-8111-111111111111"));
                case "tok-muerto" -> responder(e, 410, "{\"reason\":\"Unregistered\"}", Map.of());
                case "tok-malo" -> responder(e, 400, "{\"reason\":\"BadDeviceToken\"}", Map.of());
                default -> responder(e, 503, "{\"reason\":\"ServiceUnavailable\"}", Map.of());
            }
        });
        servidor.start();
        return new ProveedorDePushApns(
                base(), "EQUIPO1234", "CLAVE5678", "bo.aportaya.app", pem(par), TIEMPO, Clock.systemUTC());
    }

    private static KeyPair ec() throws Exception {
        KeyPairGenerator g = KeyPairGenerator.getInstance("EC");
        g.initialize(new ECGenParameterSpec("secp256r1"));
        return g.generateKeyPair();
    }

    @Test
    @DisplayName("APNs · entregado: 200 con apns-id, JWT ES256 valido, tema y collapse id")
    void apnsEntregado() throws Exception {
        KeyPair par = ec();
        var entrega = apns(par).entregar("tok-ok", "clave-6", AVISO);

        assertThat(entrega.estado()).isEqualTo(Estado.ENTREGADO);
        assertThat(entrega.idExterno()).isEqualTo("11111111-1111-4111-8111-111111111111");
        String jwt = cabeceras.get(0).get("authorization").substring("bearer ".length());
        assertThat(firmaValida(jwt, par.getPublic(), "SHA256withECDSAinP1363Format"))
                .isTrue();
        assertThat(reclamos(jwt).path("iss").asText()).isEqualTo("EQUIPO1234");
        assertThat(cabeceras.get(0))
                .containsEntry("apns-topic", "bo.aportaya.app")
                .containsEntry("apns-collapse-id", "clave-6")
                .containsEntry("apns-push-type", "alert");
        assertThat(cuerpos.get(0).path("aps").path("alert").path("title").asText())
                .isEqualTo("AportaYa");
    }

    @Test
    @DisplayName("APNs · vencimiento: el comercial lleva apns-expiration; el de dinero no")
    void apnsVencimiento() throws Exception {
        ProveedorDePush proveedor = apns(ec());
        Instant vence = Instant.parse("2026-12-26T00:00:00Z");
        proveedor.entregar("tok-ok", "clave-15", new AvisoPush("T", "C", Map.of(), Optional.of(vence)));
        proveedor.entregar("tok-ok", "clave-16", AVISO);
        assertThat(cabeceras.get(0)).containsEntry("apns-expiration", Long.toString(vence.getEpochSecond()));
        assertThat(cabeceras.get(1)).containsEntry("apns-expiration", "null");
    }

    @Test
    @DisplayName("APNs · token invalido: 410 Unregistered y 400 BadDeviceToken → TOKEN_INVALIDO")
    void apnsTokenInvalido() throws Exception {
        ProveedorDePush proveedor = apns(ec());
        assertThat(proveedor.entregar("tok-muerto", "clave-7", AVISO).estado()).isEqualTo(Estado.TOKEN_INVALIDO);
        assertThat(proveedor.entregar("tok-malo", "clave-8", AVISO).estado()).isEqualTo(Estado.TOKEN_INVALIDO);
    }

    @Test
    @DisplayName("APNs · 503 → CON_ERROR; servidor apagado → NO_DISPONIBLE")
    void apnsNoDisponible() throws Exception {
        ProveedorDePush proveedor = apns(ec());
        assertThat(proveedor.entregar("tok-caido", "clave-9", AVISO).estado()).isEqualTo(Estado.CON_ERROR);
        servidor.stop(0);
        servidor = null;
        assertThat(proveedor.entregar("tok-ok", "clave-10", AVISO).estado()).isEqualTo(Estado.NO_DISPONIBLE);
    }
}
