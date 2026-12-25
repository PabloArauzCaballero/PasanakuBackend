package bo.aportaya.plataforma.mensajeria;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.apache.kafka.clients.admin.AdminClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.kafka.config.KafkaListenerEndpointRegistry;
import org.springframework.kafka.core.KafkaAdmin;

/**
 * R12-01 (REV-12) · cada topico que escucha el servicio tiene su {@code <topico>.DLT}.
 *
 * <p>El broker de TEST y el del ensayo corren con {@code auto.create.topics.enable=false}: si la DLT no existe, mandar
 * ahi un mensaje fallido falla y el registro se vuelve a buscar: se detiene el OYENTE entero (R12-20, REV-12): el
 * manejador re-busca todas las particiones del lote, asi que un oyente que escucha varios topicos (o un patron) deja de
 * avanzar en TODOS, no solo en el de la DLT que falta. Las DLT las crea
 * {@code despliegue/host/crear-topicos.sh} desde {@code scripts/listar_topicos.py}; esto es la red de seguridad: al
 * arrancar, una linea ERROR por cada DLT que falta y el indicador {@code aportaya.kafka.cola_muerta.faltante} (cuantas
 * faltan; 0 es lo sano), para que se vea ANTES del primer fallo y no despues.
 *
 * <p>Corre en un hilo aparte y con tope: un broker caido al arrancar no traba el arranque (lo dice y sigue).
 */
public class VerificadorDeColasMuertas {

    static final String METRICA = "aportaya.kafka.cola_muerta.faltante";
    private static final Logger BITACORA = LoggerFactory.getLogger(VerificadorDeColasMuertas.class);

    private final KafkaAdmin admin;
    private final ObjectProvider<KafkaListenerEndpointRegistry> oyentes;
    private final AtomicInteger faltantes = new AtomicInteger(-1);

    public VerificadorDeColasMuertas(
            KafkaAdmin admin, ObjectProvider<KafkaListenerEndpointRegistry> oyentes, MeterRegistry metricas) {
        this.admin = admin;
        this.oyentes = oyentes;
        if (metricas != null) {
            Gauge.builder(METRICA, faltantes, AtomicInteger::get)
                    .description("DLT que faltan para los topicos que escucha el servicio (-1: sin verificar)")
                    .register(metricas);
        }
    }

    @EventListener(ApplicationReadyEvent.class)
    public void alArrancar() {
        Thread.ofPlatform().daemon().name("verificador-colas-muertas").start(this::verificar);
    }

    /** N1: si al arrancar no habia broker, se vuelve a verificar cuando aparece. */
    @EventListener(BrokerConectado.class)
    public void alConectar() {
        alArrancar();
    }

    /** Las DLT que faltan; vacio si estan todas. Publico para probarlo y para un chequeo a pedido. */
    public Set<String> verificar() {
        Set<String> escuchados = escuchados();
        List<java.util.regex.Pattern> patrones = patrones();
        if (escuchados.isEmpty() && patrones.isEmpty()) {
            faltantes.set(0);
            return Set.of();
        }
        try (AdminClient cliente = AdminClient.create(admin.getConfigurationProperties())) {
            Set<String> existentes = cliente.listTopics().names().get(15, TimeUnit.SECONDS);
            // Un oyente por patron escucha cada topico existente que coincide: cada uno necesita su DLT.
            for (String t : existentes) {
                if (!t.endsWith(ConfiguracionMensajeria.SUFIJO_COLA_MUERTA)
                        && patrones.stream().anyMatch(p -> p.matcher(t).matches())) {
                    escuchados.add(t);
                }
            }
            Set<String> faltan = new TreeSet<>();
            for (String t : escuchados) {
                if (!existentes.contains(t + ConfiguracionMensajeria.SUFIJO_COLA_MUERTA)) {
                    faltan.add(t + ConfiguracionMensajeria.SUFIJO_COLA_MUERTA);
                }
            }
            faltantes.set(faltan.size());
            if (!faltan.isEmpty()) {
                BITACORA.error(
                        "faltan {} cola(s) muerta(s) en el broker: {}. Un mensaje que falle en esos topicos DETIENE al"
                                + " oyente entero (todos sus topicos). Crearlas con despliegue/host/crear-topicos.sh",
                        faltan.size(),
                        faltan);
            }
            return faltan;
        } catch (Exception sinBroker) {
            BITACORA.warn(
                    "no se pudo verificar las colas muertas: {}",
                    sinBroker.getClass().getSimpleName());
            return Set.of();
        }
    }

    private Set<String> escuchados() {
        KafkaListenerEndpointRegistry registro = oyentes.getIfAvailable();
        if (registro == null) {
            return Set.of();
        }
        Set<String> topicos = new TreeSet<>();
        registro.getListenerContainers().forEach(c -> {
            String[] t = c.getContainerProperties().getTopics();
            if (t != null) {
                Arrays.stream(t)
                        .filter(x -> !x.endsWith(ConfiguracionMensajeria.SUFIJO_COLA_MUERTA))
                        .forEach(topicos::add);
            }
        });
        return topicos;
    }

    private List<java.util.regex.Pattern> patrones() {
        KafkaListenerEndpointRegistry registro = oyentes.getIfAvailable();
        if (registro == null) {
            return List.of();
        }
        return registro.getListenerContainers().stream()
                .map(c -> c.getContainerProperties().getTopicPattern())
                .filter(java.util.Objects::nonNull)
                .toList();
    }
}
