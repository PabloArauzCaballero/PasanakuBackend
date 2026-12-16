package bo.aportaya.notificaciones.infraestructura.correo;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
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

/** Servidor HTTP sintético de OAuth y Gmail compartido por los escenarios del adaptador. */
abstract class ServidorGmailDePrueba {
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String DESTINO = "persona.sintetica@ejemplo.invalid";
    static final Duration TIEMPO = Duration.ofSeconds(1);

    HttpServer servidor;
    final AtomicInteger pedidosDeToken = new AtomicInteger();
    final List<Map<String, String>> formularios = new CopyOnWriteArrayList<>();
    final List<String> autorizaciones = new CopyOnWriteArrayList<>();
    final List<String> mensajes = new CopyOnWriteArrayList<>();
    /** Scripted answers of the send endpoint, in order; when empty it answers 200 with an id. */
    private final Deque<int[]> guion = new ConcurrentLinkedDeque<>();

    private final Deque<String> cuerposDelGuion = new ConcurrentLinkedDeque<>();
    volatile int estadoDelToken = 200;
    volatile long demoraDelEnvioMs = 0;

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

    CorreoPorGmail adaptador(Clock reloj) {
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

    CorreoPorGmail adaptador() {
        return adaptador(Clock.systemUTC());
    }

    void guionar(int estado, String cuerpo) {
        guion.addLast(new int[] {estado});
        cuerposDelGuion.addLast(cuerpo);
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
