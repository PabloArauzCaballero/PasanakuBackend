package bo.aportaya.identidad.aplicacion;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Lo que no puede cambiar ni la demora ni el resultado de una respuesta corre aca, en otro hilo: si no, la respuesta
 * diria cual de dos caminos se tomo. Con la cola llena o un fallo, la persona vuelve a pedirlo.
 */
@Component
public class FueraDeLaRespuesta {

    private static final Logger BITACORA = LoggerFactory.getLogger(FueraDeLaRespuesta.class);
    private static final int HILOS = 2;
    private static final int COLA = 200;

    private final AtomicInteger pendientes = new AtomicInteger();
    private final ThreadPoolExecutor hilos =
            new ThreadPoolExecutor(HILOS, HILOS, 0, TimeUnit.SECONDS, new ArrayBlockingQueue<>(COLA), tarea -> {
                Thread hilo = new Thread(tarea, "fuera-de-la-respuesta");
                hilo.setDaemon(true);
                return hilo;
            });

    void ejecutar(String descripcion, Runnable tarea) {
        pendientes.incrementAndGet();
        try {
            hilos.execute(() -> {
                try {
                    tarea.run();
                } catch (RuntimeException fallo) {
                    // Solo el tipo: el mensaje de un cliente de correo puede traer la direccion.
                    BITACORA.warn(
                            "no se pudo completar ({}): {}",
                            descripcion,
                            fallo.getClass().getSimpleName());
                } finally {
                    pendientes.decrementAndGet();
                }
            });
        } catch (RejectedExecutionException llena) {
            pendientes.decrementAndGet();
            BITACORA.warn("cola llena, no se hizo: {}", descripcion);
        }
    }

    /** Sin nada pendiente ni en curso. */
    public boolean enReposo() {
        return pendientes.get() == 0;
    }
}
