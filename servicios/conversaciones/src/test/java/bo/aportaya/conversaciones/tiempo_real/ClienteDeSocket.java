package bo.aportaya.conversaciones.tiempo_real;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.handler.TextWebSocketHandler;

/**
 * Un dispositivo de prueba con un cliente WebSocket REAL ({@link StandardWebSocketClient}) que aplica los eventos con
 * la regla del cliente de tiempo-real-v1.md: aplica {@code version == local + 1}, descarta {@code <= local} y cuenta
 * los huecos (que un cliente real rellenaria por REST).
 */
final class ClienteDeSocket extends TextWebSocketHandler implements AutoCloseable {

    private static final ObjectMapper JSON = new ObjectMapper();

    final BlockingQueue<JsonNode> recibidos = new LinkedBlockingQueue<>();
    final CompletableFuture<CloseStatus> cierre = new CompletableFuture<>();
    final Map<UUID, Long> locales = new HashMap<>();
    final List<Long> aplicados = new ArrayList<>();
    int descartados;
    int huecos;
    private WebSocketSession sesion;

    static ClienteDeSocket conectar(int puerto, String subprotocolo) throws Exception {
        var cliente = new ClienteDeSocket();
        var cabeceras = new WebSocketHttpHeaders();
        if (subprotocolo != null) {
            cabeceras.setSecWebSocketProtocol(subprotocolo);
        }
        cliente.sesion = new StandardWebSocketClient()
                .execute(cliente, cabeceras, URI.create("ws://127.0.0.1:" + puerto + "/conversaciones/tiempo-real"))
                .get(10, TimeUnit.SECONDS);
        return cliente;
    }

    String protocoloAceptado() {
        return sesion.getAcceptedProtocol();
    }

    void mandar(String marco) throws Exception {
        sesion.sendMessage(new TextMessage(marco));
    }

    void mandar(Map<String, Object> marco) throws Exception {
        mandar(JSON.writeValueAsString(marco));
    }

    void mandarBinario(byte[] marco) throws Exception {
        sesion.sendMessage(new org.springframework.web.socket.BinaryMessage(marco));
    }

    /** Manda mientras el socket siga abierto; devuelve cuantos marcos salieron (para rafagas que terminan en cierre). */
    int mandarMientrasAbierto(Map<String, Object> marco, int veces) throws Exception {
        int enviados = 0;
        for (int i = 0; i < veces && sesion.isOpen() && !cierre.isDone(); i++) {
            try {
                mandar(marco);
                enviados++;
            } catch (java.io.IOException | IllegalStateException cerrado) {
                break;
            }
        }
        return enviados;
    }

    @Override
    protected void handleTextMessage(WebSocketSession s, TextMessage marco) throws Exception {
        recibidos.add(JSON.readTree(marco.getPayload()));
    }

    @Override
    public void afterConnectionClosed(WebSocketSession s, CloseStatus estado) {
        cierre.complete(estado);
    }

    int codigoDeCierre(Duration espera) throws Exception {
        return cierre.get(espera.toMillis(), TimeUnit.MILLISECONDS).getCode();
    }

    /** El siguiente marco de ese tipo (los {@code ping} se contestan solos), o falla por tiempo. */
    JsonNode esperar(String tipo, Duration espera) throws Exception {
        long limite = System.nanoTime() + espera.toNanos();
        while (System.nanoTime() < limite) {
            JsonNode m = recibidos.poll(50, TimeUnit.MILLISECONDS);
            if (m == null) {
                continue;
            }
            String t = m.path("tipo").asText();
            if ("evento".equals(t)) {
                aplicar(m);
            }
            if ("ping".equals(t) && !"ping".equals(tipo)) {
                mandar(Map.of("tipo", "pong", "n", m.get("n").asLong()));
                continue;
            }
            if (tipo.equals(t)) {
                return m;
            }
        }
        throw new AssertionError("no llego un marco " + tipo + " en " + espera);
    }

    /** Aplica eventos hasta que la conversacion llegue a {@code version} o pase el tiempo. */
    void esperarVersion(UUID conversacion, long version, Duration espera) throws Exception {
        long limite = System.nanoTime() + espera.toNanos();
        while (locales.getOrDefault(conversacion, 0L) < version && System.nanoTime() < limite) {
            JsonNode m = recibidos.poll(50, TimeUnit.MILLISECONDS);
            if (m != null && "evento".equals(m.path("tipo").asText())) {
                aplicar(m);
            } else if (m != null && "ping".equals(m.path("tipo").asText())) {
                mandar(Map.of("tipo", "pong", "n", m.get("n").asLong()));
            }
        }
    }

    /** Cuantos eventos llegan en {@code ventana} (para afirmar que NO llega nada). */
    int eventosEn(Duration ventana) throws Exception {
        int cuantos = 0;
        long limite = System.nanoTime() + ventana.toNanos();
        while (System.nanoTime() < limite) {
            JsonNode m = recibidos.poll(50, TimeUnit.MILLISECONDS);
            if (m != null && "evento".equals(m.path("tipo").asText())) {
                cuantos++;
            }
        }
        return cuantos;
    }

    /** Cuantos marcos de ese tipo llegan en {@code ventana} (para afirmar que NO llega ninguno). */
    int marcosEn(String tipo, Duration ventana) throws Exception {
        int cuantos = 0;
        long limite = System.nanoTime() + ventana.toNanos();
        while (System.nanoTime() < limite) {
            JsonNode m = recibidos.poll(50, TimeUnit.MILLISECONDS);
            if (m != null && tipo.equals(m.path("tipo").asText())) {
                cuantos++;
            }
        }
        return cuantos;
    }

    void aplicar(JsonNode evento) {
        UUID conversacion = UUID.fromString(evento.get("conversacionId").asText());
        long version = evento.get("version").asLong();
        long local = locales.getOrDefault(conversacion, 0L);
        if (version <= local) {
            descartados++;
        } else {
            if (version > local + 1) {
                huecos++;
            }
            locales.put(conversacion, version);
            aplicados.add(version);
        }
    }

    void cortar() throws Exception {
        sesion.close(CloseStatus.NORMAL);
    }

    @Override
    public void close() throws java.io.IOException {
        if (sesion != null && sesion.isOpen()) {
            sesion.close();
        }
    }
}
