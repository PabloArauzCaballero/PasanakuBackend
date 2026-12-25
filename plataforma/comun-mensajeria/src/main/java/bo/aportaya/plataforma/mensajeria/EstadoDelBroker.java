package bo.aportaya.plataforma.mensajeria;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.time.Duration;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.stream.Collectors;
import org.apache.kafka.clients.admin.AdminClient;
import org.apache.kafka.clients.admin.AdminClientConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * N1 · si el broker contesta. Con el broker sano no cuesta nada (no vuelve a sondear hasta que alguien avise de un
 * fallo); caido, sondea con espera exponencial y tope, y el log dice una vez que se cayo, un recordatorio cada cinco
 * minutos y una vez que volvio.
 *
 * <p><b>No forma parte de la preparacion (readiness).</b> Un corte de Kafka no puede sacar de servicio lo que no lo
 * necesita: los casos de uso escriben en el outbox y siguen. Se ve en {@value #METRICA} y en la edad del outbox.
 */
public class EstadoDelBroker implements BrokerDisponible {

    static final String METRICA = "aportaya.kafka.broker.disponible";
    private static final Logger BITACORA = LoggerFactory.getLogger(EstadoDelBroker.class);
    private static final Duration PLAZO = Duration.ofSeconds(3);
    private static final Duration ESPERA_INICIAL = Duration.ofSeconds(1);
    private static final Duration ENTRE_RECORDATORIOS = Duration.ofMinutes(5);

    private final BooleanSupplier sonda;
    private final Duration esperaMaxima;

    private volatile boolean disponible;
    private Duration espera = ESPERA_INICIAL;
    private long proximoSondeo = System.nanoTime();
    private long ultimoAviso;
    private boolean caidoAvisado;

    public EstadoDelBroker(BooleanSupplier sonda, Duration esperaMaxima, MeterRegistry metricas) {
        this.sonda = sonda;
        this.esperaMaxima = esperaMaxima;
        if (metricas != null) {
            Gauge.builder(METRICA, this, e -> e.disponible ? 1 : 0)
                    .description("1 si el ultimo sondeo al broker de Kafka contesto")
                    .register(metricas);
        }
    }

    /**
     * La sonda de verdad. Primero un TCP a alguno de los servidores, que no escribe nada en el log; solo si hay quien
     * escuche se le pide la descripcion del cluster con un {@link AdminClient}.
     */
    static BooleanSupplier sondaDe(Map<String, Object> configuracionDelAdmin) {
        return () -> {
            if (!hayQuienEscuche(configuracionDelAdmin.get(AdminClientConfig.BOOTSTRAP_SERVERS_CONFIG))) {
                return false;
            }
            Map<String, Object> propiedades = new HashMap<>(configuracionDelAdmin);
            propiedades.put(AdminClientConfig.REQUEST_TIMEOUT_MS_CONFIG, (int) PLAZO.toMillis());
            propiedades.put(AdminClientConfig.DEFAULT_API_TIMEOUT_MS_CONFIG, (int) PLAZO.toMillis());
            AdminClient cliente = null;
            try {
                cliente = AdminClient.create(propiedades);
                cliente.describeCluster().nodes().get(PLAZO.toMillis(), TimeUnit.MILLISECONDS);
                return true;
            } catch (InterruptedException interrumpido) {
                Thread.currentThread().interrupt();
                return false;
            } catch (Exception sinBroker) {
                BITACORA.debug("el broker no contesta", sinBroker);
                return false;
            } finally {
                if (cliente != null) {
                    cliente.close(Duration.ofSeconds(1));
                }
            }
        };
    }

    static boolean hayQuienEscuche(Object servidores) {
        String lista = servidores instanceof Collection<?> varios
                ? varios.stream().map(String::valueOf).collect(Collectors.joining(","))
                : String.valueOf(servidores);
        for (String servidor : lista.split(",")) {
            int corte = servidor.lastIndexOf(':');
            if (corte < 0) {
                continue;
            }
            String nombre = servidor.substring(0, corte).trim().replace("[", "").replace("]", "");
            try (Socket enchufe = new Socket()) {
                String esquema = "://";
                int inicio = nombre.indexOf(esquema);
                enchufe.connect(
                        new InetSocketAddress(
                                inicio < 0 ? nombre : nombre.substring(inicio + esquema.length()),
                                Integer.parseInt(servidor.substring(corte + 1).trim())),
                        (int) PLAZO.toMillis());
                return true;
            } catch (IOException | IllegalArgumentException nadie) {
                BITACORA.debug("sin respuesta de {}", servidor, nadie);
            }
        }
        return false;
    }

    @Override
    public boolean disponible() {
        if (disponible) {
            return true;
        }
        synchronized (this) {
            return System.nanoTime() - proximoSondeo >= 0 ? comprobar() : disponible;
        }
    }

    @Override
    public synchronized boolean comprobar() {
        boolean contesta = sonda.getAsBoolean();
        long ahora = System.nanoTime();
        if (contesta) {
            if (caidoAvisado) {
                BITACORA.info("Kafka volvio: se reanudan la publicacion y los oyentes");
                caidoAvisado = false;
            }
            espera = ESPERA_INICIAL;
            proximoSondeo = ahora;
        } else {
            if (!caidoAvisado || ahora - ultimoAviso >= ENTRE_RECORDATORIOS.toNanos()) {
                BITACORA.warn(
                        "Kafka no contesta: los eventos quedan PENDIENTE en el outbox y los oyentes esperan; el HTTP sigue");
                caidoAvisado = true;
                ultimoAviso = ahora;
            }
            proximoSondeo = ahora + espera.toNanos();
            espera = espera.multipliedBy(2).compareTo(esperaMaxima) > 0 ? esperaMaxima : espera.multipliedBy(2);
        }
        disponible = contesta;
        return contesta;
    }
}
