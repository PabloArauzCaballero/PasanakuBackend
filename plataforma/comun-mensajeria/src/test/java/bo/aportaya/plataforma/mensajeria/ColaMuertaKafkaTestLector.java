package bo.aportaya.plataforma.mensajeria;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;

/** Lee los valores de {@code <topico>.DLT} con un consumidor aparte, real; espera hasta encontrar algo o vencer. */
final class ColaMuertaKafkaTestLector {

    private ColaMuertaKafkaTestLector() {}

    static List<String> leer(String servidores, String topico) {
        var propiedades = Map.<String, Object>of(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG,
                servidores,
                ConsumerConfig.GROUP_ID_CONFIG,
                "lector-" + UUID.randomUUID(),
                ConsumerConfig.AUTO_OFFSET_RESET_CONFIG,
                "earliest",
                ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG,
                StringDeserializer.class,
                ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG,
                StringDeserializer.class);
        List<String> leidos = new ArrayList<>();
        try (var consumidor = new KafkaConsumer<String, String>(propiedades)) {
            consumidor.subscribe(List.of(topico + ConfiguracionMensajeria.SUFIJO_COLA_MUERTA));
            long hasta = System.nanoTime() + Duration.ofSeconds(60).toNanos();
            while (leidos.isEmpty() && System.nanoTime() < hasta) {
                consumidor.poll(Duration.ofMillis(500)).forEach(r -> leidos.add(r.value()));
            }
        }
        return leidos;
    }
}
