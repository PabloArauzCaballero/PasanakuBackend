package bo.aportaya.notificaciones.infraestructura.clientes;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import org.springframework.web.client.RestClient;

/**
 * DOBLE declarado (regla 65) de un servicio dueño: HTTP real del JDK que contesta, en orden, las respuestas
 * encoladas (la última se repite). NO es el productor real: los endpoints que pide notificaciones todavía no existen del
 * lado de grupos, aportes, entregas ni nucleo-financiero (PLAN · H12).
 */
final class DuenoDeEnsayo implements AutoCloseable {

    record Pedido(String metodo, String rutaYConsulta, String autorizacion, String traza) {}

    record Respuesta(int estado, String cuerpo, long demoraMs) {}

    private final HttpServer servidor;
    private final Queue<Respuesta> respuestas = new ConcurrentLinkedQueue<>();
    private volatile Respuesta ultima = new Respuesta(200, "{}", 0);
    final List<Pedido> recibidos = new CopyOnWriteArrayList<>();

    DuenoDeEnsayo() throws IOException {
        servidor = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        servidor.createContext("/", intercambio -> {
            recibidos.add(new Pedido(
                    intercambio.getRequestMethod(),
                    intercambio.getRequestURI().toString(),
                    intercambio.getRequestHeaders().getFirst("Authorization"),
                    intercambio.getRequestHeaders().getFirst("X-Request-Id")));
            Respuesta r = respuestas.poll();
            if (r == null) {
                r = ultima;
            } else {
                ultima = r;
            }
            try {
                if (r.demoraMs() > 0) {
                    Thread.sleep(r.demoraMs());
                }
                byte[] bytes = r.cuerpo().getBytes(StandardCharsets.UTF_8);
                intercambio.getResponseHeaders().add("Content-Type", "application/json");
                intercambio.sendResponseHeaders(r.estado(), bytes.length == 0 ? -1 : bytes.length);
                if (bytes.length > 0) {
                    intercambio.getResponseBody().write(bytes);
                }
            } catch (InterruptedException | IOException cortado) {
                Thread.currentThread().interrupt();
            } finally {
                intercambio.close();
            }
        });
        servidor.start();
    }

    DuenoDeEnsayo responde(int estado, String cuerpo) {
        respuestas.add(new Respuesta(estado, cuerpo, 0));
        return this;
    }

    DuenoDeEnsayo tarda(long ms, String cuerpo) {
        respuestas.add(new Respuesta(200, cuerpo, ms));
        return this;
    }

    String url() {
        return "http://" + servidor.getAddress().getHostString() + ":"
                + servidor.getAddress().getPort();
    }

    static RestClient.Builder constructor() {
        return RestClient.builder();
    }

    @Override
    public void close() {
        servidor.stop(0);
    }
}
