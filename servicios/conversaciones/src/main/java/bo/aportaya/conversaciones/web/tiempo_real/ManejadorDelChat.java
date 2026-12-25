package bo.aportaya.conversaciones.web.tiempo_real;

import bo.aportaya.conversaciones.aplicacion.EnvioDeMensajes.MensajeAEnviar;
import bo.aportaya.conversaciones.aplicacion.EnvioDeMensajes.MensajeGuardado;
import bo.aportaya.conversaciones.aplicacion.tiempo_real.AutorizacionEnVivo;
import bo.aportaya.conversaciones.aplicacion.tiempo_real.CU153AutenticarSocket;
import bo.aportaya.conversaciones.aplicacion.tiempo_real.EnvioPorSocket;
import bo.aportaya.conversaciones.aplicacion.tiempo_real.LecturaEnVivo;
import bo.aportaya.conversaciones.dominio.Lado;
import bo.aportaya.conversaciones.dominio.puertos.DependenciaNoDisponible;
import bo.aportaya.conversaciones.dominio.tiempo_real.AmbitoDeBoleto;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.web.errores.LimiteDeUsoExcedido;
import jakarta.annotation.PreDestroy;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.BinaryMessage;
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

    private final CU153AutenticarSocket autenticacion;
    private final AutorizacionEnVivo autorizacion;
    private final EnvioPorSocket envio;
    private final ObjectProvider<LecturaEnVivo> lectura;
    private final SocketsEnVivo sockets;
    private final int maximoReanudar;
    private final Duration envioMaximo;
    private final int colaMaximaBytes;
    private final int marcosPorSegundo;
    private final int rafagaDeMarcos;
    private final LatidosDelSocket latidos;
    private final DisciplinaDelSocket disciplina;

    public ManejadorDelChat(
            CU153AutenticarSocket autenticacion,
            AutorizacionEnVivo autorizacion,
            EnvioPorSocket envio,
            ObjectProvider<LecturaEnVivo> lectura,
            SocketsEnVivo sockets,
            LatidosDelSocket latidos,
            @Value("${aportaya.conversaciones.tiempo-real.max-reanudar}") int maximoReanudar,
            // Backpressure por socket (skill realtime-websockets §6): un cliente que no drena en este tiempo o acumula
            // mas que esto se desconecta con 1008 y reanuda. Configuracion tecnica, no regulatoria.
            @Value("${aportaya.conversaciones.tiempo-real.envio-maximo:PT10S}") Duration envioMaximo,
            @Value("${aportaya.conversaciones.tiempo-real.cola-maxima-bytes:524288}") int colaMaximaBytes,
            // Limite de marcos por socket (ADR-071 §8): pasado, `error` y a los tres en 10 s cierre 4429.
            @Value("${aportaya.conversaciones.tiempo-real.marcos-por-segundo:20}") int marcosPorSegundo,
            @Value("${aportaya.conversaciones.tiempo-real.rafaga-de-marcos:40}") int rafagaDeMarcos) {
        this.autenticacion = autenticacion;
        this.autorizacion = autorizacion;
        this.envio = envio;
        this.lectura = lectura;
        this.sockets = sockets;
        this.latidos = latidos;
        this.maximoReanudar = maximoReanudar;
        this.envioMaximo = envioMaximo;
        this.colaMaximaBytes = colaMaximaBytes;
        this.marcosPorSegundo = marcosPorSegundo;
        this.rafagaDeMarcos = rafagaDeMarcos;
        this.disciplina = new DisciplinaDelSocket(autorizacion);
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession sesion) throws Exception {
        if (!RutaDelSocket.SUBPROTOCOLO.equals(sesion.getAcceptedProtocol())) {
            sesion.close(CloseStatus.PROTOCOL_ERROR);
            return;
        }
        ConexionEnVivo conexion = new ConexionEnVivo(
                sesion, (int) envioMaximo.toMillis(), colaMaximaBytes, marcosPorSegundo, rafagaDeMarcos);
        sesion.getAttributes().put(CONEXION, conexion);
        sockets.abrir(conexion);
        latidos.plazoParaAutenticar(conexion);
    }

    @Override
    protected void handleTextMessage(WebSocketSession sesion, TextMessage marco) {
        ConexionEnVivo conexion = (ConexionEnVivo) sesion.getAttributes().get(CONEXION);
        if (conexion == null || !disciplina.admitido(conexion)) {
            return;
        }
        Marcos.Entrante entrante;
        try {
            entrante = Marcos.leer(marco.getPayload());
        } catch (Marcos.MarcoInvalido invalido) {
            disciplina.invalido(conexion, "AP-RT-01", "Marco invalido");
            return;
        }
        try {
            if (!conexion.autenticada()) {
                if ("autenticar".equals(entrante.tipo())) {
                    autenticar(conexion, entrante);
                } else {
                    disciplina.invalido(conexion, "AP-RT-03", "Primero hay que autenticar");
                }
                return;
            }
            if (conexion.ambito() != AmbitoDeBoleto.CHAT && !"pong".equals(entrante.tipo())) {
                disciplina.invalido(conexion, "AP-RT-01", "Este canal solo recibe avisos");
                return;
            }
            switch (entrante.tipo()) {
                case "enviar" -> enviar(conexion, entrante);
                case "leido" -> leido(conexion, entrante);
                case "escribiendo" -> escribiendo(conexion, entrante);
                case "pong" -> conexion.pong(entrante.cuerpo().get("n").asLong());
                default -> disciplina.invalido(conexion, "AP-RT-01", "El socket ya esta autenticado");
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
        boolean soloAvisos = identidad.get().ambito() != AmbitoDeBoleto.CHAT;
        if (!soloAvisos && !autorizacion.disponible()) {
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
        conexion.ambito(identidad.get().ambito());
        conexion.autenticar(
                usuario, identidad.get().sesionId(), soloAvisos ? List.of() : autorizacion.sociosQueAtiende(usuario));
        conexion.cancelarTareas();
        conexion.enviar(Marcos.listo(usuario));
        if (soloAvisos) {
            // Un boleto de soporte no abre el chat: se reanuda pidiendo por REST desde la ultima secuencia.
            reanudar = List.of();
        }
        if (reanudar.size() > maximoReanudar) {
            conexion.enviar(Marcos.error("AP-CU153-04", null, "Demasiadas conversaciones para reanudar"));
            reanudar = reanudar.subList(0, maximoReanudar);
        }
        for (Marcos.Reanudar r : reanudar) {
            sockets.reanudar(conexion, r.conversacionId(), r.version());
        }
        latidos.programar(conexion);
        BITACORA.info("socket {} autenticado; reanuda {} conversaciones", conexion.id(), reanudar.size());
    }

    private void enviar(ConexionEnVivo conexion, Marcos.Entrante entrante) {
        UUID conversacionId = entrante.conversacionId();
        MensajeAEnviar mensaje = Marcos.mensaje(entrante.cuerpo());
        if (!autenticacion.sesionVigente(conexion.sesionId())) {
            conexion.cerrar(ConexionEnVivo.BOLETO_INVALIDO);
            return;
        }
        if (disciplina.ajena(conexion, conversacionId, mensaje.idCliente()).isEmpty()) {
            return;
        }
        MensajeGuardado guardado;
        try {
            guardado = envio.enviar(conexion.usuarioId(), conversacionId, mensaje);
        } catch (ErrorDeNegocio negocio) {
            conexion.enviar(Marcos.error(negocio.codigo().valor(), mensaje.idCliente(), negocio.getMessage()));
            return;
        } catch (LimiteDeUsoExcedido limite) {
            disciplina.excedido(conexion, mensaje.idCliente(), "Demasiados envios por minuto");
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
        if (disciplina.ajena(conexion, conversacionId, null).isEmpty()) {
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
        Optional<Lado> lado = disciplina.ajena(conexion, conversacionId, null);
        if (lado.isEmpty()) {
            return;
        }
        if (conexion.puedeAvisarEscribiendo(conversacionId, Instant.now())) {
            sockets.escribiendo(conexion, conversacionId, lado.get());
        }
    }

    /** El protocolo es solo de texto: un marco binario es un marco invalido (AP-RT-01), no un cierre 1003. */
    @Override
    protected void handleBinaryMessage(WebSocketSession sesion, BinaryMessage marco) {
        ConexionEnVivo conexion = (ConexionEnVivo) sesion.getAttributes().get(CONEXION);
        if (conexion != null && disciplina.admitido(conexion)) {
            disciplina.invalido(conexion, "AP-RT-01", "Solo se aceptan marcos de texto");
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
    }
}
