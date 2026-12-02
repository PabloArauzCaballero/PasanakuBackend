package bo.aportaya.aportes.consumo;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.function.Supplier;
import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.TopicPartition;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.stereotype.Component;

/**
 * R8-13 · relee {@code aportaya.grupos.periodo_abierto} DESDE EL PRINCIPIO, con un consumidor propio que NO confirma offsets
 * y no se suma al grupo del listener: lo que el manejador de errores de la plataforma dio por procesado tras agotar su
 * backoff (offset confirmado sin marca de consumido) vuelve a estar a la vista.
 *
 * <p>Lee hasta los offsets finales tomados AL EMPEZAR, ni uno mas: lo que se publique durante la vuelta lo atiende el
 * listener o la vuelta siguiente. Si no llega a esos offsets dentro del plazo, corta con excepcion (la vuelta falla y lo
 * cuenta); nunca devuelve una lectura a medias como si fuera completa.
 *
 * <p>Limite declarado: alcanza lo que el broker todavia retiene del topico (por omision, 7 dias).
 */
@Component
public class RelecturaDePeriodosAbiertosKafka {

    static final String TOPICO = "aportaya.grupos.periodo_abierto";

    private final Supplier<Consumer<String, String>> consumidores;

    /**
     * La fabrica que Spring Boot configura para todos los listeners del servicio ({@code DefaultKafkaConsumerFactory<?, ?>},
     * con los deserializadores de texto por omision: los mismos que reciben {@code ConsumerRecord<String, String>}).
     */
    @Autowired
    @SuppressWarnings("unchecked")
    public RelecturaDePeriodosAbiertosKafka(ConsumerFactory<?, ?> fabrica) {
        this(() -> (Consumer<String, String>)
                fabrica.createConsumer(null, "reconciliacion-periodos", null, propiedades()));
    }

    /** Con un consumidor a medida: lo usan las pruebas, con el {@code MockConsumer} de kafka-clients. */
    public RelecturaDePeriodosAbiertosKafka(Supplier<Consumer<String, String>> consumidores) {
        this.consumidores = consumidores;
    }

    private static Properties propiedades() {
        Properties p = new Properties();
        p.put(ConsumerConfig.ENABLE_AUTO_COMMIT_CONFIG, "false");
        p.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        return p;
    }

    /** Todo lo publicado en el topico antes de empezar. Excepcion si no se completa dentro de {@code plazo}. */
    public List<ConsumerRecord<String, String>> desdeElPrincipio(Duration plazo) {
        long vence = System.nanoTime() + plazo.toNanos();
        try (Consumer<String, String> c = consumidores.get()) {
            var info = c.partitionsFor(TOPICO);
            if (info == null || info.isEmpty()) {
                return List.of();
            }
            List<TopicPartition> particiones = info.stream()
                    .map(p -> new TopicPartition(TOPICO, p.partition()))
                    .toList();
            c.assign(particiones);
            c.seekToBeginning(particiones);
            Map<TopicPartition, Long> fin = c.endOffsets(particiones);
            List<ConsumerRecord<String, String>> leidos = new ArrayList<>();
            while (!alcanzo(c, fin)) {
                if (System.nanoTime() > vence) {
                    throw new IllegalStateException("La relectura de " + TOPICO + " no llego al final en " + plazo
                            + ": se deja para la vuelta siguiente.");
                }
                for (ConsumerRecord<String, String> r : c.poll(Duration.ofMillis(200))) {
                    TopicPartition tp = new TopicPartition(r.topic(), r.partition());
                    if (r.offset() < fin.getOrDefault(tp, 0L)) {
                        leidos.add(r);
                    }
                }
            }
            return List.copyOf(leidos);
        }
    }

    private static boolean alcanzo(Consumer<String, String> c, Map<TopicPartition, Long> fin) {
        return fin.entrySet().stream().allMatch(e -> c.position(e.getKey()) >= e.getValue());
    }
}
