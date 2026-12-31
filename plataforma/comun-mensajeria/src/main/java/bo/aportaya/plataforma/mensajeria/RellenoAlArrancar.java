package bo.aportaya.plataforma.mensajeria;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicReference;
import net.javacrumbs.shedlock.core.LockConfiguration;
import net.javacrumbs.shedlock.core.LockProvider;
import net.javacrumbs.shedlock.core.SimpleLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.SmartLifecycle;
import org.springframework.context.event.EventListener;

/**
 * Lanza el relleno de indicadores en un hilo propio. Spring declara el servicio listo recien cuando terminan los oyentes
 * de {@link ApplicationReadyEvent}: rellenar ahi mismo retenia el «listo» varios minutos y el despliegue se daba por
 * fallido. Tampoco va al planificador, que comparte sus hilos con el relevo del outbox.
 *
 * <p>Comparte el candado del disparo diario, asi que no corren a la vez ni en dos replicas. Al apagar no se empieza otro
 * periodo; si el que esta en curso no termina a tiempo, se suelta el candado para que el arranque siguiente rellene.
 */
public class RellenoAlArrancar implements SmartLifecycle {

    private static final Logger LOG = LoggerFactory.getLogger(RellenoAlArrancar.class);

    /** Docker mata a los 10 s de pedir la parada: esto deja 7 para el resto (web, oyentes, planificador, base). */
    private static final Duration ESPERA_AL_APAGAR = Duration.ofSeconds(3);

    private static final Duration CANDADO_COMO_MUCHO = Duration.ofMinutes(30);

    private final PublicacionDeIndicadores publicacion;
    private final LockProvider candados;
    private final AtomicReference<SimpleLock> tomado = new AtomicReference<>();

    private volatile boolean corriendo;
    private Thread hilo;

    public RellenoAlArrancar(PublicacionDeIndicadores publicacion, LockProvider candados) {
        this.publicacion = publicacion;
        this.candados = candados;
    }

    @EventListener(ApplicationReadyEvent.class)
    public synchronized void lanzar() {
        if (!corriendo || hilo != null || !publicacion.hayRelleno()) {
            return;
        }
        hilo = Thread.ofPlatform().daemon().name("relleno-de-indicadores").start(this::rellenar);
    }

    private void rellenar() {
        try {
            var candado = candados.lock(new LockConfiguration(
                    Instant.now(), PublicacionDeIndicadores.CANDADO, CANDADO_COMO_MUCHO, Duration.ZERO));
            if (candado.isEmpty()) {
                // El disparo diario solo repone los ultimos dias: los meses anteriores quedan con hueco.
                LOG.warn("relleno de indicadores NO hecho: el candado esta tomado; se hara en el proximo arranque");
                return;
            }
            tomado.set(candado.get());
            try {
                publicacion.rellenar(() -> corriendo);
            } finally {
                soltar();
            }
        } catch (RuntimeException fallo) {
            LOG.warn("relleno de indicadores interrumpido: {}", fallo.getClass().getSimpleName());
        }
    }

    private void soltar() {
        var candado = tomado.getAndSet(null);
        if (candado != null) {
            candado.unlock();
        }
    }

    @Override
    public synchronized void start() {
        corriendo = true;
    }

    @Override
    public void stop() {
        corriendo = false;
        Thread activo;
        synchronized (this) {
            activo = hilo;
        }
        if (activo == null) {
            return;
        }
        try {
            if (!activo.join(ESPERA_AL_APAGAR)) {
                LOG.warn("el relleno de indicadores no termino el periodo en curso antes de apagar");
                activo.interrupt();
                soltar();
            }
        } catch (InterruptedException interrumpido) {
            Thread.currentThread().interrupt();
        }
    }

    @Override
    public boolean isRunning() {
        return corriendo;
    }
}
