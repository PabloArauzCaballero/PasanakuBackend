package bo.aportaya.conversaciones.web.tiempo_real;

import bo.aportaya.conversaciones.aplicacion.EnvioDeMensajes.MensajeAEnviar;
import bo.aportaya.conversaciones.aplicacion.EnvioDeMensajes.MensajeGuardado;
import bo.aportaya.conversaciones.aplicacion.tiempo_real.AutorizacionEnVivo;
import bo.aportaya.conversaciones.aplicacion.tiempo_real.CU153AutenticarSocket;
import bo.aportaya.conversaciones.aplicacion.tiempo_real.EnvioPorSocket;
import bo.aportaya.conversaciones.aplicacion.tiempo_real.LecturaEnVivo;
import bo.aportaya.conversaciones.dominio.Lado;
import bo.aportaya.conversaciones.dominio.puertos.DependenciaNoDisponible;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.web.errores.LimiteDeUsoExcedido;
import jakarta.annotation.PreDestroy;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

/**
 * El canal en vivo {@code aportaya.chat.v1} (CU-153, ADR-071, tiempo-real-v1.md). Transporte y nada mas: el boleto lo
 * canjea {@link CU153AutenticarSocket}, el mensaje lo guarda el caso de uso de L1 por {@link EnvioPorSocket}, la
 * lectura la marca {@link LecturaEnVivo} y los eventos salen del feed por {@link SocketsEnVivo}.
 *
 * <p>Privacidad (regla 90.2): el boleto no se loguea; la bitacora lleva el id del socket y los de conversacion, nunca
 * texto, ubicacion ni nombres.
 */
@Component
public class ManejadorDelChat extends TextWebSocketHandler {

    private static final Logger BITACORA = LoggerFactory.getLogger(ManejadorDelChat.class);
    private static final String CONEXION = "aportaya.conexion";
    private static final int LIMITE_DE_ENVIO_MS = 10_000;
    private static final int LIMITE_DE_COLA_BYTES = 512 * 1024;

    private final CU153AutenticarSocket autenticacion;
    private final AutorizacionEnVivo autorizacion;
    private final EnvioPorSocket envio;
    private final ObjectProvider<LecturaEnVivo> lectura;
    private final SocketsEnVivo sockets;
    private final Duration autenticarEn;
    private final Duration pingCada;
    private final Duration revalidarCada;
    private final int maximoReanudar;
    private final ScheduledExecutorService reloj = Executors.newScheduledThreadPool(2, r -> {
        Thread hilo = new Thread(r, "socket-chat-latido");
        hilo.setDaemon(true);
        return hilo;
    });

    public ManejadorDelChat(
            CU153AutenticarSocket autenticacion,
            AutorizacionEnVivo autorizacion,
            EnvioPorSocket envio,
            ObjectProvider<LecturaEnVivo> lectura,
            SocketsEnVivo sockets,
            @Value("${aportaya.conversaciones.tiempo-real.autenticar-en}") Duration autenticarEn,
            @Value("${aportaya.conversaciones.tiempo-real.ping-cada}") Duration pingCada,
            @Value("${aportaya.conversaciones.tiempo-real.revalidar-sesion-cada}") Duration revalidarCada,
            @Value("${aportaya.conversaciones.tiempo-real.max-reanudar}") int maximoReanudar) {
        this.autenticacion = autenticacion;
        this.autorizacion = autorizacion;
        this.envio = envio;
        this.lectura = lectura;
        this.sockets = sockets;
        this.autenticarEn = autenticarEn;
        this.pingCada = pingCada;
        this.revalidarCada = revalidarCada;
        this.maximoReanudar = maximoReanudar;
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession sesion) throws Exception {
        if (!RutaDelSocket.SUBPROTOCOLO.equals(sesion.getAcceptedProtocol())) {
            sesion.close(CloseStatus.PROTOCOL_ERROR);
            return;
        }
        ConexionEnVivo conexion = new ConexionEnVivo(sesion, LIMITE_DE_ENVIO_MS, LIMITE_DE_COLA_BYTES);
        sesion.getAttributes().put(CONEXION, conexion);
        sockets.abrir(conexion);
        conexion.programada(reloj.schedule(
                () -> {
                    if (!conexion.autenticada()) {
                        conexion.cerrar(ConexionEnVivo.SIN_AUTENTICAR);
                    }
                },
                autenticarEn.toMillis(),
                TimeUnit.MILLISECONDS));
    }

    @Override
    protected void handleTextMessage(WebSocketSession sesion, TextMessage marco) {
        ConexionEnVivo conexion = (ConexionEnVivo) sesion.getAttributes().get(CONEXION);
        if (conexion == null) {
            return;
        }
        Marcos.Entrante entrante;
        try {
            entrante = Marcos.leer(marco.getPayload());
        } catch (Marcos.MarcoInvalido invalido) {
            invalido(conexion, "AP-RT-01", "Marco invalido");
            return;
        }
        try {
            if (!conexion.autenticada()) {
                if ("autenticar".equals(entrante.tipo())) {
                    autenticar(conexion, entrante);
                } else {
                    invalido(conexion, "AP-RT-03", "Primero hay que autenticar");
                }
                return;
            }
            switch (entrante.tipo()) {
                case "enviar" -> enviar(conexion, entrante);
                case "leido" -> leido(conexion, entrante);
                case "escribiendo" -> escribiendo(conexion, entrante);
                case "pong" -> conexion.pong(entrante.cuerpo().get("n").asLong());
                default -> invalido(conexion, "AP-RT-01", "El socket ya esta autenticado");
            }
        } catch (RuntimeException inesperado) {
            BITACORA.warn(
                    "socket {} error interno en marco {}: {}",
                    conexion.id(),
                    entrante.tipo(),
                    inesperado.getClass().getSimpleName());
            conexion.cerrar(CloseStatus.SERVER_ERROR);
        }
    }

    private void autenticar(ConexionEnVivo conexion, Marcos.Entrante entrante) {
        List<Marcos.Reanudar> reanudar = Marcos.reanudar(entrante.cuerpo(), Integer.MAX_VALUE);
        Optional<CU153AutenticarSocket.Identidad> identidad =
                autenticacion.autenticar(entrante.cuerpo().get("boleto").asText(), conexion.correlacion());
        if (identidad.isEmpty()) {
            conexion.cerrar(ConexionEnVivo.BOLETO_INVALIDO);
            return;
        }
        if (!autorizacion.disponible()) {
            // Sin los puertos de L1 no se puede autorizar nada: falla cerrado (despues de validar el boleto, para que
            // un boleto invalido responda 4401 siempre igual).
            conexion.cerrar(CloseStatus.SERVER_ERROR);
            return;
        }
        UUID usuario = identidad.get().usuarioId();
        if (!sockets.admite(usuario)) {
            conexion.cerrar(ConexionEnVivo.DEMASIADAS);
            return;
        }
        conexion.autenticar(usuario, identidad.get().sesionId(), autorizacion.sociosQueAtiende(usuario));
        conexion.cancelarTareas();
        conexion.enviar(Marcos.listo(usuario));
        if (reanudar.size() > maximoReanudar) {
            conexion.enviar(Marcos.error("AP-CU153-04", null, "Demasiadas conversaciones para reanudar"));
            reanudar = reanudar.subList(0, maximoReanudar);
        }
        for (Marcos.Reanudar r : reanudar) {
            sockets.reanudar(conexion, r.conversacionId(), r.version());
        }
        programarLatidos(conexion);
        BITACORA.info("socket {} autenticado; reanuda {} conversaciones", conexion.id(), reanudar.size());
    }

    private void programarLatidos(ConexionEnVivo conexion) {
        conexion.programada(reloj.scheduleAtFixedRate(
                () -> {
                    if (conexion.pingsSinPong() >= 2) {
                        conexion.cerrar(CloseStatus.GOING_AWAY);
                        return;
                    }
                    conexion.enviar(Marcos.ping(conexion.siguientePing()));
                },
                pingCada.toMillis(),
                pingCada.toMillis(),
                TimeUnit.MILLISECONDS));
        conexion.programada(reloj.scheduleAtFixedRate(
                () -> {
                    if (!autenticacion.sesionVigente(conexion.sesionId())) {
                        conexion.cerrar(ConexionEnVivo.BOLETO_INVALIDO);
                        return;
                    }
                    try {
                        sockets.revisarAcceso(conexion);
                    } catch (RuntimeException caido) {
                        BITACORA.debug("revalidacion del socket {} fallo", conexion.id());
                    }
                },
                revalidarCada.toMillis(),
                revalidarCada.toMillis(),
                TimeUnit.MILLISECONDS));
    }

    private void enviar(ConexionEnVivo conexion, Marcos.Entrante entrante) {
        UUID conversacionId = entrante.conversacionId();
        MensajeAEnviar mensaje = Marcos.mensaje(entrante.cuerpo());
        if (!autenticacion.sesionVigente(conexion.sesionId())) {
            conexion.cerrar(ConexionEnVivo.BOLETO_INVALIDO);
            return;
        }
        if (autorizacion.ladoDe(conexion.usuarioId(), conversacionId).isEmpty()) {
            conexion.enviar(Marcos.error("AP-RT-02", mensaje.idCliente(), "La conversacion no existe"));
            return;
        }
        MensajeGuardado guardado;
        try {
            guardado = envio.enviar(conexion.usuarioId(), conversacionId, mensaje);
        } catch (ErrorDeNegocio negocio) {
            conexion.enviar(Marcos.error(negocio.codigo().valor(), mensaje.idCliente(), negocio.getMessage()));
            return;
        } catch (LimiteDeUsoExcedido limite) {
            conexion.enviar(Marcos.error("AP-CU152-05", mensaje.idCliente(), "Demasiados envios por minuto"));
            return;
        } catch (DependenciaNoDisponible caida) {
            conexion.enviar(Marcos.error("AP-CU152-07", mensaje.idCliente(), "Servicio no disponible, reintentar"));
            return;
        }
        conexion.enviar(Marcos.ack(
                mensaje.idCliente(),
                guardado.mensajeId(),
                guardado.secuencia(),
                guardado.version(),
                guardado.repetido()));
        // Camino corto en esta replica; las demas lo reciben por Kafka (y lo repetido se descarta por version).
        sockets.alPublicarse(conversacionId, guardado.version(), conexion.usuarioId(), null);
    }

    private void leido(ConexionEnVivo conexion, Marcos.Entrante entrante) {
        UUID conversacionId = entrante.conversacionId();
        long hasta = entrante.cuerpo().get("hastaSecuencia").asLong();
        if (autorizacion.ladoDe(conexion.usuarioId(), conversacionId).isEmpty()) {
            conexion.enviar(Marcos.error("AP-RT-02", null, "La conversacion no existe"));
            return;
        }
        LecturaEnVivo marcador = lectura.getIfAvailable();
        if (marcador == null) {
            return;
        }
        try {
            marcador.marcar(conexion.usuarioId(), conversacionId, hasta, conexion.correlacion())
                    .forEach(version -> sockets.alPublicarse(conversacionId, version, conexion.usuarioId(), null));
        } catch (ErrorDeNegocio negocio) {
            conexion.enviar(Marcos.error(negocio.codigo().valor(), null, negocio.getMessage()));
        }
    }

    private void escribiendo(ConexionEnVivo conexion, Marcos.Entrante entrante) {
        UUID conversacionId = entrante.conversacionId();
        Optional<Lado> lado = autorizacion.ladoDe(conexion.usuarioId(), conversacionId);
        if (lado.isEmpty()) {
            conexion.enviar(Marcos.error("AP-RT-02", null, "La conversacion no existe"));
            return;
        }
        if (conexion.puedeAvisarEscribiendo(conversacionId, Instant.now())) {
            sockets.escribiendo(conexion, conversacionId, lado.get());
        }
    }

    private void invalido(ConexionEnVivo conexion, String codigo, String mensaje) {
        conexion.enviar(Marcos.error(codigo, null, mensaje));
        if (conexion.otroInvalido(Instant.now())) {
            conexion.cerrar(CloseStatus.POLICY_VIOLATION);
        }
    }

    @Override
    public void afterConnectionClosed(WebSocketSession sesion, CloseStatus estado) {
        ConexionEnVivo conexion = (ConexionEnVivo) sesion.getAttributes().get(CONEXION);
        if (conexion != null) {
            conexion.cancelarTareas();
            sockets.cerrar(conexion);
        }
    }

    @Override
    public void handleTransportError(WebSocketSession sesion, Throwable error) {
        BITACORA.debug(
                "socket {} error de transporte: {}",
                sesion.getId(),
                error.getClass().getSimpleName());
    }

    @PreDestroy
    void apagar() {
        sockets.apagar();
        reloj.shutdownNow();
    }
}
