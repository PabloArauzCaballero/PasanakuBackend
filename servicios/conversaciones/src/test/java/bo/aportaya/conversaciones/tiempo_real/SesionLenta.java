package bo.aportaya.conversaciones.tiempo_real;

import java.net.InetSocketAddress;
import java.net.URI;
import java.security.Principal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import org.springframework.http.HttpHeaders;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.WebSocketExtension;
import org.springframework.web.socket.WebSocketMessage;
import org.springframework.web.socket.WebSocketSession;

/**
 * DOBLE de la sesion de Tomcat de un cliente que NO LEE (R0 de #642, hallazgo 3): el primer {@code sendMessage} se
 * queda bloqueado como cuando el buffer TCP del otro lado esta lleno. Registra el PRIMER cierre que le piden, que es el
 * codigo que el cliente veria. No es un socket real: aca se prueba que codigo elige el servidor ante la contrapresion.
 */
final class SesionLenta implements WebSocketSession {

    final CompletableFuture<CloseStatus> cierre = new CompletableFuture<>();
    final CountDownLatch bloqueada = new CountDownLatch(1);
    private final CountDownLatch soltar = new CountDownLatch(1);
    private final Map<String, Object> atributos = new ConcurrentHashMap<>();
    private final String id = UUID.randomUUID().toString();

    void soltar() {
        soltar.countDown();
    }

    @Override
    public void sendMessage(WebSocketMessage<?> marco) throws java.io.IOException {
        bloqueada.countDown();
        try {
            soltar.await();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new java.io.IOException("interrumpido", e);
        }
    }

    @Override
    public void close(CloseStatus estado) {
        cierre.complete(estado);
    }

    @Override
    public void close() {
        close(CloseStatus.NORMAL);
    }

    @Override
    public boolean isOpen() {
        return !cierre.isDone();
    }

    @Override
    public String getId() {
        return id;
    }

    @Override
    public String getAcceptedProtocol() {
        return "aportaya.chat.v1";
    }

    @Override
    public Map<String, Object> getAttributes() {
        return atributos;
    }

    @Override
    public URI getUri() {
        return URI.create("ws://127.0.0.1/conversaciones/tiempo-real");
    }

    @Override
    public HttpHeaders getHandshakeHeaders() {
        return new HttpHeaders();
    }

    @Override
    public Principal getPrincipal() {
        return null;
    }

    @Override
    public InetSocketAddress getLocalAddress() {
        return null;
    }

    @Override
    public InetSocketAddress getRemoteAddress() {
        return null;
    }

    @Override
    public void setTextMessageSizeLimit(int limite) {}

    @Override
    public int getTextMessageSizeLimit() {
        return 65_536;
    }

    @Override
    public void setBinaryMessageSizeLimit(int limite) {}

    @Override
    public int getBinaryMessageSizeLimit() {
        return 65_536;
    }

    @Override
    public List<WebSocketExtension> getExtensions() {
        return List.of();
    }
}
