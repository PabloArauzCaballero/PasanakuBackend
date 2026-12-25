package bo.aportaya.conversaciones.web.tiempo_real;

import bo.aportaya.conversaciones.aplicacion.tiempo_real.CU153AutenticarSocket;
import jakarta.annotation.PreDestroy;
import java.time.Duration;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;

/**
 * Los relojes de cada socket (tiempo-real-v1.md): el plazo para {@code autenticar} (4408), el {@code ping} cada
 * {@code ping-cada} con cierre 1001 a los dos sin {@code pong}, y la revalidacion de la sesion y del acceso cada
 * {@code revalidar-sesion-cada} (sesion revocada → 4401; conversaciones perdidas → se dejan de seguir, y sin ninguna
 * 4403). Un hilo programado compartido por todos los sockets de la replica.
 */
@Component
public class LatidosDelSocket {

    private static final Logger BITACORA = LoggerFactory.getLogger(LatidosDelSocket.class);

    private final CU153AutenticarSocket autenticacion;
    private final SocketsEnVivo sockets;
    private final Duration autenticarEn;
    private final Duration pingCada;
    private final Duration revalidarCada;
    private final ScheduledExecutorService reloj = Executors.newScheduledThreadPool(2, r -> {
        Thread hilo = new Thread(r, "socket-chat-latido");
        hilo.setDaemon(true);
        return hilo;
    });

    public LatidosDelSocket(
            CU153AutenticarSocket autenticacion,
            SocketsEnVivo sockets,
            @Value("${aportaya.conversaciones.tiempo-real.autenticar-en}") Duration autenticarEn,
            @Value("${aportaya.conversaciones.tiempo-real.ping-cada}") Duration pingCada,
            @Value("${aportaya.conversaciones.tiempo-real.revalidar-sesion-cada}") Duration revalidarCada) {
        this.autenticacion = autenticacion;
        this.sockets = sockets;
        this.autenticarEn = autenticarEn;
        this.pingCada = pingCada;
        this.revalidarCada = revalidarCada;
    }

    /** Sin {@code autenticar} a tiempo → 4408. */
    void plazoParaAutenticar(ConexionEnVivo conexion) {
        conexion.programada(reloj.schedule(
                () -> {
                    if (!conexion.autenticada()) {
                        conexion.cerrar(ConexionEnVivo.SIN_AUTENTICAR);
                    }
                },
                autenticarEn.toMillis(),
                TimeUnit.MILLISECONDS));
    }

    /** Ping y revalidacion, desde que el socket queda autenticado. */
    void programar(ConexionEnVivo conexion) {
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
                () -> revalidar(conexion), revalidarCada.toMillis(), revalidarCada.toMillis(), TimeUnit.MILLISECONDS));
    }

    private void revalidar(ConexionEnVivo conexion) {
        if (!autenticacion.sesionVigente(conexion.sesionId())) {
            conexion.cerrar(ConexionEnVivo.BOLETO_INVALIDO);
            return;
        }
        try {
            sockets.revisarAcceso(conexion);
        } catch (RuntimeException caido) {
            BITACORA.debug("revalidacion del socket {} fallo", conexion.id());
        }
    }

    @PreDestroy
    void apagar() {
        reloj.shutdownNow();
    }
}
