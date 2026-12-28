package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.dominio.puertos.CorreoDeVerificacion;
import bo.aportaya.identidad.dominio.puertos.CupoDeCorreos;
import bo.aportaya.identidad.infraestructura.ClaveOlvidadaRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Reloj;
import jakarta.annotation.PreDestroy;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Manda el codigo FUERA de la respuesta: lo que tarda el proveedor de correo no le dice a quien pide si la cuenta existe.
 *
 * <p>Si el correo no sale (el proveedor falla o la cola esta llena), el codigo se descarta y no gasta el cupo: la persona
 * pide otro. Un reinicio con envios en la cola pierde esos correos por el mismo motivo; el codigo vence solo.
 */
@Component
public class EnvioDeClaveOlvidada {

    private static final Logger BITACORA = LoggerFactory.getLogger(EnvioDeClaveOlvidada.class);
    private static final int HILOS = 2;
    private static final int COLA = 200;
    private static final int SEGUNDOS_PARA_TERMINAR = 10;

    private final CorreoDeVerificacion correo;
    private final ClaveOlvidadaRepositorio codigos;
    private final CupoDeCorreos cupo;
    private final Datos datos;
    private final TransactionTemplate transaccion;
    private final Reloj reloj;
    private final Executor ejecutor;

    @Autowired
    public EnvioDeClaveOlvidada(
            CorreoDeVerificacion correo,
            ClaveOlvidadaRepositorio codigos,
            CupoDeCorreos cupo,
            Datos datos,
            TransactionTemplate transaccion,
            Reloj reloj) {
        this(
                correo,
                codigos,
                cupo,
                datos,
                transaccion,
                reloj,
                new ThreadPoolExecutor(HILOS, HILOS, 0, TimeUnit.SECONDS, new ArrayBlockingQueue<>(COLA), tarea -> {
                    Thread hilo = new Thread(tarea, "clave-olvidada-correo");
                    hilo.setDaemon(true);
                    return hilo;
                }));
    }

    public EnvioDeClaveOlvidada(
            CorreoDeVerificacion correo,
            ClaveOlvidadaRepositorio codigos,
            CupoDeCorreos cupo,
            Datos datos,
            TransactionTemplate transaccion,
            Reloj reloj,
            Executor ejecutor) {
        this.correo = correo;
        this.codigos = codigos;
        this.cupo = cupo;
        this.datos = datos;
        this.transaccion = transaccion;
        this.reloj = reloj;
        this.ejecutor = ejecutor;
    }

    void mandar(CU09PedirClaveOlvidada.PorEnviar envio) {
        try {
            ejecutor.execute(() -> enviar(envio));
        } catch (RejectedExecutionException llena) {
            BITACORA.warn("cola de correos de recuperacion llena; el pedido {} se descarta", envio.pedidoId());
            cupo.devolver(envio.reserva(), llena);
            descartar(envio);
        }
    }

    /** Un aviso sin codigo; si no sale, quedan los demas canales. */
    void avisarCorreoReemplazado(String anterior, UUID reserva) {
        try {
            ejecutor.execute(() -> {
                try {
                    correo.avisarCorreoReemplazado(anterior);
                } catch (RuntimeException fallo) {
                    BITACORA.warn(
                            "el aviso al correo anterior no salio ({})",
                            fallo.getClass().getSimpleName());
                    cupo.devolver(reserva, fallo);
                }
            });
        } catch (RejectedExecutionException llena) {
            BITACORA.warn("cola de correos llena: el aviso al correo anterior no sale");
            cupo.devolver(reserva, llena);
        }
    }

    private void enviar(CU09PedirClaveOlvidada.PorEnviar envio) {
        try {
            correo.enviarCodigoDeClaveOlvidada(envio.destino(), envio.codigo(), envio.vigencia());
        } catch (RuntimeException fallo) {
            // Solo el tipo de la falla: el mensaje del proveedor puede traer el destino (regla 90.2.1).
            BITACORA.warn(
                    "el correo del pedido {} no salio ({})",
                    envio.pedidoId(),
                    fallo.getClass().getSimpleName());
            cupo.devolver(envio.reserva(), fallo);
            descartar(envio);
            return;
        }
        transaccion.executeWithoutResult(t -> datos.conContexto(envio.ctx(), dsl -> {
            codigos.marcarEntregado(dsl, envio.pedidoId(), ahora());
            return null;
        }));
    }

    private void descartar(CU09PedirClaveOlvidada.PorEnviar envio) {
        transaccion.executeWithoutResult(t -> datos.conContexto(envio.ctx(), dsl -> {
            codigos.descartar(dsl, envio.pedidoId(), ahora());
            return null;
        }));
    }

    private OffsetDateTime ahora() {
        return reloj.ahora().atOffset(ZoneOffset.UTC);
    }

    /** Termina lo que ya estaba saliendo antes de apagar. */
    @PreDestroy
    void cerrar() throws InterruptedException {
        if (ejecutor instanceof ExecutorService servicio) {
            servicio.shutdown();
            servicio.awaitTermination(SEGUNDOS_PARA_TERMINAR, TimeUnit.SECONDS);
        }
    }
}
