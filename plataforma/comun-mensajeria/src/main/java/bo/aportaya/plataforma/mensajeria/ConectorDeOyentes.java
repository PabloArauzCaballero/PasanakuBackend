package bo.aportaya.plataforma.mensajeria;

import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.SmartLifecycle;
import org.springframework.kafka.config.KafkaListenerEndpointRegistry;
import org.springframework.kafka.listener.MessageListenerContainer;

/**
 * N1 · arranca los {@code @KafkaListener} cuando el broker contesta, y no antes. Con el nombre del broker sin
 * resolver, construir un consumidor lanza {@code ConfigException} y tumbaba el arranque entero: el contenedor entraba
 * en un bucle de reinicios. Aca el servicio levanta, atiende HTTP y los oyentes se suman despues.
 *
 * <p>Con el broker arriba se arranca en el mismo hilo del arranque: el comportamiento es el de siempre. Los
 * contenedores quedan con {@code autoStartup=false} ({@link ConfiguracionDeHilos}); para no escuchar nada se usa
 * {@code spring.kafka.listener.auto-startup=false}, no el atributo de la anotacion.
 */
public class ConectorDeOyentes implements SmartLifecycle {

    private static final Logger BITACORA = LoggerFactory.getLogger(ConectorDeOyentes.class);
    private static final Duration CADA = Duration.ofSeconds(1);

    private final ObjectProvider<KafkaListenerEndpointRegistry> oyentes;
    private final BrokerDisponible broker;
    private final ApplicationEventPublisher eventos;

    private volatile boolean corriendo;
    private Thread hilo;

    public ConectorDeOyentes(
            ObjectProvider<KafkaListenerEndpointRegistry> oyentes,
            BrokerDisponible broker,
            ApplicationEventPublisher eventos) {
        this.oyentes = oyentes;
        this.broker = broker;
        this.eventos = eventos;
    }

    @Override
    public synchronized void start() {
        if (corriendo) {
            return;
        }
        corriendo = true;
        KafkaListenerEndpointRegistry registro = oyentes.getIfAvailable();
        if (registro == null || registro.getListenerContainers().isEmpty()) {
            return;
        }
        if (broker.disponible() && arrancar(registro)) {
            return;
        }
        hilo = Thread.ofPlatform().daemon().name("conector-de-oyentes").start(() -> insistir(registro));
    }

    private void insistir(KafkaListenerEndpointRegistry registro) {
        while (corriendo) {
            try {
                Thread.sleep(CADA);
            } catch (InterruptedException interrumpido) {
                Thread.currentThread().interrupt();
                return;
            }
            // La espera exponencial y su tope los lleva EstadoDelBroker: esto solo pregunta.
            if (broker.disponible() && arrancar(registro)) {
                eventos.publishEvent(new BrokerConectado());
                return;
            }
        }
    }

    private synchronized boolean arrancar(KafkaListenerEndpointRegistry registro) {
        boolean todos = true;
        for (MessageListenerContainer contenedor : registro.getListenerContainers()) {
            if (!corriendo || contenedor.isRunning()) {
                continue;
            }
            try {
                contenedor.start();
            } catch (RuntimeException fallo) {
                BITACORA.warn(
                        "el oyente {} no arranco ({}): se reintenta",
                        contenedor.getListenerId(),
                        fallo.getClass().getSimpleName());
                broker.comprobar();
                todos = false;
            }
        }
        return todos;
    }

    @Override
    public synchronized void stop() {
        corriendo = false;
        if (hilo != null) {
            hilo.interrupt();
        }
    }

    @Override
    public boolean isRunning() {
        return corriendo;
    }

    /** Despues del registro de Spring Kafka ({@code MAX_VALUE - 100}), que ya no arranca nada solo. */
    @Override
    public int getPhase() {
        return Integer.MAX_VALUE - 50;
    }
}
