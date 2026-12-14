package bo.aportaya.notificaciones.infraestructura.correo;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.notificaciones.aplicacion.CU83DespacharLote.AdaptadorMensajeria.Resultado;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * The real Gmail adapter against a local HTTP DOUBLE of the two Google endpoints it uses (rule 65: no Gmail
 * credentials in this session). The double follows the documented contract: {@code POST /token} (form
 * {@code grant_type=refresh_token}) answers {@code access_token}/{@code expires_in}; {@code POST
 * /gmail/v1/users/me/messages/send} receives {@code {"raw": base64url(RFC 2822)}} and answers a Message with
 * {@code id}. Three levels: correct, boundary and invalid. Synthetic data only.
 */
class CorreoPorGmailTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String DESTINO = "persona.sintetica@ejemplo.invalid";
    private static final Duration TIEMPO = Duration.ofSeconds(1);

    private HttpServer servidor;
    private final AtomicInteger pedidosDeToken = new AtomicInteger();
    private final List<Map<String, String>> formularios = new CopyOnWriteArrayList<>();
    private final List<String> autorizaciones = new CopyOnWriteArrayList<>();
    private final List<String> mensajes = new CopyOnWriteArrayList<>();
    /** Scripted answers of the send endpoint, in order; when empty it answers 200 with an id. */
    private final Deque<int[]> guion = new ConcurrentLinkedDeque<>();

    private final Deque<String> cuerposDelGuion = new ConcurrentLinkedDeque<>();
    private volatile int estadoDelToken = 200;
    private volatile long demoraDelEnvioMs = 0;

    @BeforeEach
    void levantar() throws IOException {
        servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        servidor.createContext("/token", e -> {
            pedidosDeToken.incrementAndGet();
            formularios.add(formulario(new String(e.getRequestBody().readAllBytes(), StandardCharsets.UTF_8)));
            if (estadoDelToken != 200) {
                responder(e, estadoDelToken, "{\"error\":\"invalid_grant\"}");
                return;
            }
            responder(
                    e,
                    200,
                    "{\"access_token\":\"acceso-" + pedidosDeToken.get()
                            + "\",\"expires_in\":3599,\"token_type\":\"Bearer\"}");
        });
        servidor.createContext("/gmail/v1/users/me/messages/send", e -> {
            autorizaciones.add(e.getRequestHeaders().getFirst("Authorization"));
            String raw = JSON.readTree(e.getRequestBody()).path("raw").asText();
            mensajes.add(new String(Base64.getUrlDecoder().decode(raw), StandardCharsets.UTF_8));
            if (demoraDelEnvioMs > 0) {
                try {
                    Thread.sleep(demoraDelEnvioMs);
                } catch (InterruptedException ignorada) {
                    Thread.currentThread().interrupt();
                }
            }
            int[] siguiente = guion.pollFirst();
            if (siguiente != null) {
                responder(e, siguiente[0], cuerposDelGuion.pollFirst());
                return;
            }
            responder(e, 200, "{\"id\":\"gmail-" + mensajes.size() + "\",\"threadId\":\"hilo\"}");
        });
        servidor.start();
    }

    @AfterEach
    void bajar() {
        try {
            servidor.stop(0);
        } catch (IllegalStateException yaDetenido) {
            // apagado() already stopped it.
        }
    }

    private CorreoPorGmail adaptador(Clock reloj) {
        String base = "http://127.0.0.1:" + servidor.getAddress().getPort();
        return new CorreoPorGmail(
                base,
                base + "/token",
                "cliente-sintetico",
                "secreto-sintetico",
                "refresco-sintetico",
                "avisos@aportaya.example",
                TIEMPO,
                reloj);
    }

    private CorreoPorGmail adaptador() {
        return adaptador(Clock.systemUTC());
    }

    private void guionar(int estado, String cuerpo) {
        guion.addLast(new int[] {estado});
        cuerposDelGuion.addLast(cuerpo);
    }

    // ------------------------------------------------------------------ correcto

    @Test
    @DisplayName(
            "correcto: refresh token → access token → messages.send con raw base64url RFC 2822; 200 → aceptado con el id")
    void correcto() {
        Resultado r = adaptador().enviar(DESTINO, "Tu aporte", "Hola, tu aporte quedo registrado.", "clave-1");

        assertThat(r).isEqualTo(new Resultado(true, "gmail-1", null));
        assertThat(formularios).singleElement().satisfies(f -> {
            assertThat(f).containsEntry("grant_type", "refresh_token");
            assertThat(f).containsEntry("refresh_token", "refresco-sintetico");
            assertThat(f).containsEntry("client_id", "cliente-sintetico");
            assertThat(f).containsEntry("client_secret", "secreto-sintetico");
        });
        assertThat(autorizaciones).containsExactly("Bearer acceso-1");
        String mime = mensajes.get(0);
        assertThat(mime).contains("From: AportaYa <avisos@aportaya.example>\r\n");
        assertThat(mime).contains("To: " + DESTINO + "\r\n");
        assertThat(mime).contains("Content-Type: text/plain; charset=UTF-8\r\n");
        assertThat(asunto(mime)).isEqualTo("Tu aporte");
        assertThat(cuerpo(mime)).isEqualTo("Hola, tu aporte quedo registrado.");
        assertThat(mime).containsPattern("Message-ID: <[0-9a-f]{40}@aportaya\\.example>\r\n");
        // The idempotency key itself never travels in a header: only its hash.
        assertThat(mime).doesNotContain("clave-1");
    }

    // ------------------------------------------------------------------ limite

    @Test
    @DisplayName("limite: el access token se reusa mientras vive y se renueva un minuto antes de vencer")
    void tokenReusadoYRenovado() {
        var ahora = new Instant[] {Instant.parse("2026-12-12T12:00:00Z")};
        Clock reloj = new Clock() {
            @Override
            public ZoneOffset getZone() {
                return ZoneOffset.UTC;
            }

            @Override
            public Clock withZone(java.time.ZoneId zona) {
                return this;
            }

            @Override
            public Instant instant() {
                return ahora[0];
            }
        };
        CorreoPorGmail gmail = adaptador(reloj);
        gmail.enviar(DESTINO, "a", "b", "k1");
        gmail.enviar(DESTINO, "a", "b", "k2");
        assertThat(pedidosDeToken).hasValue(1);

        ahora[0] = ahora[0].plusSeconds(3599 - 59); // inside the last minute of validity
        gmail.enviar(DESTINO, "a", "b", "k3");
        assertThat(pedidosDeToken).hasValue(2);
        assertThat(autorizaciones).containsExactly("Bearer acceso-1", "Bearer acceso-1", "Bearer acceso-2");
    }

    @Test
    @DisplayName("limite: la misma clave da el mismo Message-ID (reintento de CU-83) y otra clave, otro")
    void messageIdDeterministico() {
        CorreoPorGmail gmail = adaptador();
        gmail.enviar(DESTINO, "a", "b", "envio-42");
        gmail.enviar(DESTINO, "a", "b", "envio-42");
        gmail.enviar(DESTINO, "a", "b", "envio-43");
        assertThat(idDelMensaje(mensajes.get(0))).isEqualTo(idDelMensaje(mensajes.get(1)));
        assertThat(idDelMensaje(mensajes.get(0))).isNotEqualTo(idDelMensaje(mensajes.get(2)));
    }

    @Test
    @DisplayName("limite: asunto y cuerpo con tildes, ñ y emoji llegan intactos (UTF-8); asunto nulo usa «AportaYa»")
    void utf8YAsuntoNulo() {
        CorreoPorGmail gmail = adaptador();
        String texto = "Señora Peña: tu cuota vence mañana 🙂\nLínea dos.";
        gmail.enviar(DESTINO, "Recordatorio: cuota de diciembre — año 2026", texto, "k");
        gmail.enviar(DESTINO, null, "x", "k2");
        assertThat(asunto(mensajes.get(0))).isEqualTo("Recordatorio: cuota de diciembre — año 2026");
        assertThat(cuerpo(mensajes.get(0))).isEqualTo(texto);
        assertThat(asunto(mensajes.get(1))).isEqualTo("AportaYa");
    }

    // ------------------------------------------------------------------ invalido

    @Test
    @DisplayName("invalido: un destinatario con salto de linea (inyeccion de cabeceras) se rechaza sin llamar a Gmail")
    void destinatarioConSaltoDeLinea() {
        Resultado r = adaptador().enviar("a@ejemplo.invalid\r\nBcc: otro@ejemplo.invalid", "a", "b", "k");
        assertThat(r).isEqualTo(new Resultado(false, null, CorreoPorGmail.DESTINATARIO_INVALIDO));
        assertThat(pedidosDeToken).hasValue(0);
        assertThat(mensajes).isEmpty();
    }

    @Test
    @DisplayName("invalido: OAuth responde invalid_grant (400) → CREDENCIAL_RECHAZADA, sin llamar a messages.send")
    void refreshTokenRevocado() {
        estadoDelToken = 400;
        Resultado r = adaptador().enviar(DESTINO, "a", "b", "k");
        assertThat(r).isEqualTo(new Resultado(false, null, CorreoPorGmail.CREDENCIAL_RECHAZADA));
        assertThat(mensajes).isEmpty();
    }

    @Test
    @DisplayName("invalido: 401 authError → CREDENCIAL_RECHAZADA y el proximo envio pide un token nuevo")
    void accesoVencido() {
        CorreoPorGmail gmail = adaptador();
        guionar(401, "{\"error\":{\"code\":401,\"errors\":[{\"reason\":\"authError\"}]}}");
        assertThat(gmail.enviar(DESTINO, "a", "b", "k"))
                .isEqualTo(new Resultado(false, null, CorreoPorGmail.CREDENCIAL_RECHAZADA));
        assertThat(gmail.enviar(DESTINO, "a", "b", "k")).isEqualTo(new Resultado(true, "gmail-2", null));
        assertThat(pedidosDeToken).hasValue(2);
    }

    @Test
    @DisplayName("invalido: 403 userRateLimitExceeded y 429 → CUOTA_AGOTADA (CU-83 reintenta con backoff)")
    void cuota() {
        CorreoPorGmail gmail = adaptador();
        guionar(403, "{\"error\":{\"code\":403,\"errors\":[{\"reason\":\"userRateLimitExceeded\"}]}}");
        guionar(429, "{\"error\":{\"code\":429}}");
        guionar(403, "{\"error\":{\"code\":403,\"errors\":[{\"reason\":\"insufficientPermissions\"}]}}");
        assertThat(gmail.enviar(DESTINO, "a", "b", "k").codigoError()).isEqualTo(CorreoPorGmail.CUOTA_AGOTADA);
        assertThat(gmail.enviar(DESTINO, "a", "b", "k").codigoError()).isEqualTo(CorreoPorGmail.CUOTA_AGOTADA);
        // A 403 that is not about quota is a rejection, not a rate limit.
        assertThat(gmail.enviar(DESTINO, "a", "b", "k").codigoError()).isEqualTo(CorreoPorGmail.MENSAJE_RECHAZADO);
    }

    @Test
    @DisplayName("invalido: 500 backendError y un 200 sin id → PROVEEDOR_NO_DISPONIBLE; 400 → MENSAJE_RECHAZADO")
    void caidasYRechazos() {
        CorreoPorGmail gmail = adaptador();
        guionar(500, "{\"error\":{\"code\":500,\"errors\":[{\"reason\":\"backendError\"}]}}");
        guionar(200, "{}");
        guionar(400, "{\"error\":{\"code\":400}}");
        List<String> codigos = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            Resultado r = gmail.enviar(DESTINO, "a", "b", "k");
            assertThat(r.aceptado()).isFalse();
            codigos.add(r.codigoError());
        }
        assertThat(codigos)
                .containsExactly(
                        CorreoPorGmail.PROVEEDOR_NO_DISPONIBLE,
                        CorreoPorGmail.PROVEEDOR_NO_DISPONIBLE,
                        CorreoPorGmail.MENSAJE_RECHAZADO);
    }

    @Test
    @DisplayName("invalido: Gmail no contesta dentro del tiempo maximo → PROVEEDOR_NO_DISPONIBLE, sin colgar el hilo")
    void sinRespuesta() {
        demoraDelEnvioMs = TIEMPO.toMillis() * 3;
        long inicio = System.nanoTime();
        Resultado r = adaptador().enviar(DESTINO, "a", "b", "k");
        long ms = Duration.ofNanos(System.nanoTime() - inicio).toMillis();
        assertThat(r).isEqualTo(new Resultado(false, null, CorreoPorGmail.PROVEEDOR_NO_DISPONIBLE));
        assertThat(ms).isLessThan(TIEMPO.toMillis() * 3);
    }

    @Test
    @DisplayName("invalido: Gmail apagado (puerto cerrado) → PROVEEDOR_NO_DISPONIBLE")
    void apagado() {
        CorreoPorGmail gmail = adaptador();
        servidor.stop(0);
        assertThat(gmail.enviar(DESTINO, "a", "b", "k").codigoError())
                .isEqualTo(CorreoPorGmail.PROVEEDOR_NO_DISPONIBLE);
    }

    // ------------------------------------------------------------------ helpers

    private static String asunto(String mime) {
        String linea =
                mime.lines().filter(l -> l.startsWith("Subject: ")).findFirst().orElseThrow();
        String b64 = linea.substring("Subject: =?UTF-8?B?".length(), linea.length() - 2);
        return new String(Base64.getDecoder().decode(b64), StandardCharsets.UTF_8);
    }

    private static String cuerpo(String mime) {
        String b64 = mime.substring(mime.indexOf("\r\n\r\n") + 4);
        return new String(Base64.getMimeDecoder().decode(b64), StandardCharsets.UTF_8);
    }

    private static String idDelMensaje(String mime) {
        return mime.lines()
                .filter(l -> l.startsWith("Message-ID: "))
                .findFirst()
                .orElseThrow();
    }

    private static Map<String, String> formulario(String cuerpo) {
        Map<String, String> campos = new LinkedHashMap<>();
        for (String par : cuerpo.split("&")) {
            String[] kv = par.split("=", 2);
            campos.put(
                    URLDecoder.decode(kv[0], StandardCharsets.UTF_8),
                    kv.length > 1 ? URLDecoder.decode(kv[1], StandardCharsets.UTF_8) : "");
        }
        return campos;
    }

    private static void responder(HttpExchange e, int estado, String cuerpo) throws IOException {
        byte[] b = (cuerpo == null ? "" : cuerpo).getBytes(StandardCharsets.UTF_8);
        e.getResponseHeaders().add("Content-Type", "application/json");
        e.sendResponseHeaders(estado, b.length == 0 ? -1 : b.length);
        if (b.length > 0) {
            e.getResponseBody().write(b);
        }
        e.close();
    }
}
