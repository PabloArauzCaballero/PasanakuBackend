package bo.aportaya.publicidad.enlaces.aplicacion;

import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.publicidad.enlaces.dominio.Apertura;
import bo.aportaya.publicidad.enlaces.infraestructura.AperturaRepositorio;
import bo.aportaya.publicidad.socios.aplicacion.TransaccionDeSocios;
import jakarta.annotation.PreDestroy;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * CU-187 · Cuenta aperturas sin hacer esperar ni fallar a quien abre.
 *
 * <p>Se cuenta aparte, con una cola acotada: si la base esta lenta o caida, se pierden cuentas, nunca redirecciones. Lo
 * perdido queda en el registro, sin codigo ni agente.
 */
@Service
public class ContadorDeAperturas {

    public static final ZoneId BOLIVIA = ZoneId.of("America/La_Paz");

    private static final Logger REGISTRO = LoggerFactory.getLogger(ContadorDeAperturas.class);
    private static final UUID PROCESO = UUID.nameUUIDFromBytes("publicidad.enlaces.contar".getBytes());
    private static final int HILOS = 2;
    private static final int EN_ESPERA = 1_000;

    private final TransaccionDeSocios transaccion;
    private final AperturaRepositorio aperturas;
    private final Reloj reloj;
    private final Executor ejecutor;

    @Autowired
    public ContadorDeAperturas(TransaccionDeSocios transaccion, AperturaRepositorio aperturas, Reloj reloj) {
        this(
                transaccion,
                aperturas,
                reloj,
                new ThreadPoolExecutor(
                        HILOS,
                        HILOS,
                        0,
                        TimeUnit.SECONDS,
                        new ArrayBlockingQueue<>(EN_ESPERA),
                        (tarea, pool) -> REGISTRO.warn("apertura sin contar: la cola esta llena")));
    }

    public ContadorDeAperturas(
            TransaccionDeSocios transaccion, AperturaRepositorio aperturas, Reloj reloj, Executor ejecutor) {
        this.transaccion = transaccion;
        this.aperturas = aperturas;
        this.reloj = reloj;
        this.ejecutor = ejecutor;
    }

    public void contar(Apertura apertura, Traza traza) {
        LocalDate dia = LocalDate.ofInstant(reloj.ahora(), BOLIVIA);
        ejecutor.execute(() -> {
            try {
                transaccion.en(ContextoSesion.deSistema(PROCESO, traza), dsl -> {
                    aperturas.sumar(dsl, apertura, dia);
                    return null;
                });
            } catch (RuntimeException fallo) {
                REGISTRO.warn("apertura sin contar: {}", fallo.getClass().getSimpleName());
            }
        });
    }

    @PreDestroy
    void cerrar() {
        if (ejecutor instanceof ExecutorService propio) {
            propio.shutdown();
        }
    }
}
