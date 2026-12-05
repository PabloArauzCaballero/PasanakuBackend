package bo.aportaya.conversaciones.web.tiempo_real;

import java.io.IOException;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.ConcurrentWebSocketSessionDecorator;
import org.springframework.web.socket.handler.SessionLimitExceededException;

/**
 * Una conexion abierta en ESTA replica. Lo que guarda en memoria es optimizacion, no verdad (skill
 * realtime-websockets §5): {@code ultimas} es la ultima version enviada por conversacion, para no repetir ni saltear al
 * mezclar la reanudacion con lo que llega en vivo; si la replica muere, el cliente reanuda desde su version y el feed
 * de la base completa.
 *
 * <p>El envio pasa por {@link ConcurrentWebSocketSessionDecorator} con cola acotada: un cliente lento no frena al
 * consumidor de Kafka ni a los demas sockets; al pasar el limite se lo desconecta con 1008 y reanuda.
 */
final class ConexionEnVivo {

    private static final Logger BITACORA = LoggerFactory.getLogger(ConexionEnVivo.class);

    static final CloseStatus BOLETO_INVALIDO = new CloseStatus(4401, "AP-CU153-01");
    static final CloseStatus SIN_ACCESO = new CloseStatus(4403, "sin acceso");
    static final CloseStatus SIN_AUTENTICAR = new CloseStatus(4408, "sin autenticar");
    static final CloseStatus DEMASIADAS = new CloseStatus(4429, "demasiadas conexiones");

    private final WebSocketSession sesion;
    private final String correlacion = UUID.randomUUID().toString();
    private final Map<UUID, Long> ultimas = new HashMap<>();
    private final Map<UUID, Instant> escribiendo = new HashMap<>();
    private final Deque<Instant> invalidos = new ArrayDeque<>();
    private final List<ScheduledFuture<?>> tareas = new java.util.concurrent.CopyOnWriteArrayList<>();
    private final AtomicLong pingsSinPong = new AtomicLong();
    private final AtomicInteger numeroDePing = new AtomicInteger();

    private volatile UUID usuarioId;
    private volatile UUID sesionId;
    private volatile List<UUID> socios = List.of();

    ConexionEnVivo(WebSocketSession sesion, int limiteDeEnvioMs, int limiteDeCola) {
        this.sesion = new ConcurrentWebSocketSessionDecorator(
                sesion, limiteDeEnvioMs, limiteDeCola, ConcurrentWebSocketSessionDecorator.OverflowStrategy.TERMINATE);
    }

    String id() {
        return sesion.getId();
    }

    String correlacion() {
        return correlacion;
    }

    boolean autenticada() {
        return usuarioId != null;
    }

    void autenticar(UUID usuario, UUID sesion, List<UUID> sociosQueAtiende) {
        this.sesionId = sesion;
        this.socios = List.copyOf(sociosQueAtiende);
        this.usuarioId = usuario;
    }

    UUID usuarioId() {
        return usuarioId;
    }

    UUID sesionId() {
        return sesionId;
    }

    void socios(List<UUID> sociosQueAtiende) {
        this.socios = List.copyOf(sociosQueAtiende);
    }

    /** Le puede interesar el evento: es el cliente, atiende al socio, o ya sigue esa conversacion. */
    synchronized boolean candidata(UUID conversacionId, UUID clienteId, UUID socioId) {
        return ultimas.containsKey(conversacionId)
                || (clienteId != null && clienteId.equals(usuarioId))
                || (socioId != null && socios.contains(socioId));
    }

    synchronized Optional<Long> ultima(UUID conversacionId) {
        return Optional.ofNullable(ultimas.get(conversacionId));
    }

    synchronized void seguir(UUID conversacionId, long version) {
        ultimas.merge(conversacionId, version, Math::max);
    }

    /** Quita la conversacion; {@code true} si con eso el socket se quedo sin ninguna (→ 4403). */
    synchronized boolean dejarDeSeguir(UUID conversacionId) {
        return ultimas.remove(conversacionId) != null && ultimas.isEmpty();
    }

    synchronized List<UUID> seguidas() {
        return List.copyOf(ultimas.keySet());
    }

    /** {@code escribiendo}: maximo 1 cada 3 s por conversacion (tiempo-real-v1.md). */
    synchronized boolean puedeAvisarEscribiendo(UUID conversacionId, Instant ahora) {
        Instant previo = escribiendo.get(conversacionId);
        if (previo != null && previo.plusSeconds(3).isAfter(ahora)) {
            return false;
        }
        escribiendo.put(conversacionId, ahora);
        return true;
    }

    /** Tres marcos invalidos en 10 s → 1008. */
    synchronized boolean otroInvalido(Instant ahora) {
        invalidos.addLast(ahora);
        while (!invalidos.isEmpty() && invalidos.peekFirst().isBefore(ahora.minusSeconds(10))) {
            invalidos.removeFirst();
        }
        return invalidos.size() >= 3;
    }

    int siguientePing() {
        pingsSinPong.incrementAndGet();
        return numeroDePing.incrementAndGet();
    }

    long pingsSinPong() {
        return pingsSinPong.get();
    }

    void pong(long n) {
        if (n == numeroDePing.get()) {
            pingsSinPong.set(0);
        }
    }

    void programada(ScheduledFuture<?> tarea) {
        tareas.add(tarea);
    }

    void cancelarTareas() {
        tareas.forEach(t -> t.cancel(false));
        tareas.clear();
    }

    boolean abierta() {
        return sesion.isOpen();
    }

    void enviar(String marco) {
        if (!sesion.isOpen()) {
            return;
        }
        try {
            sesion.sendMessage(new TextMessage(marco));
        } catch (SessionLimitExceededException lento) {
            BITACORA.info("socket {} lento: se cierra 1008 para que reanude", sesion.getId());
            cerrar(CloseStatus.POLICY_VIOLATION);
        } catch (IOException | IllegalStateException caido) {
            BITACORA.debug("socket {} no acepto el marco", sesion.getId());
        }
    }

    void cerrar(CloseStatus estado) {
        cancelarTareas();
        try {
            if (sesion.isOpen()) {
                sesion.close(estado);
            }
        } catch (IOException | IllegalStateException yaCerrado) {
            BITACORA.debug("socket {} ya estaba cerrado", sesion.getId());
        }
    }
}
