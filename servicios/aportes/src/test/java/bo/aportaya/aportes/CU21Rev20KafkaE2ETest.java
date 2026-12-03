package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.mensajeria.Relevo;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.common.header.Header;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaTemplate;

/**
 * REV-20 · mitad PRODUCTORA del E2E con Kafka real: CU-21 completa un periodo, el relevo REAL de comun-mensajeria
 * publica la fila del outbox en un Kafka real (Testcontainers) y se lee el registro tal como lo recibe cualquier
 * consumidor. El registro (clave, cabeceras, valor) se vuelca a {@code build/rev20-registro.json} para que la mitad
 * CONSUMIDORA ({@code entregas}) lo lea con el lector de produccion. Datos sinteticos.
 */
class CU21Rev20KafkaE2ETest extends BaseDePeriodoRecaudado {

    private static final String TEMA = "aportaya.aportes.periodo_recaudado";
    // Kafka REAL levantado aparte (docker apache/kafka:3.8.1): el KafkaContainer no carga en este classpath.
    private static final String BOOTSTRAP = System.getenv().getOrDefault("REV20_KAFKA", "127.0.0.1:9092");

    @Test
    @DisplayName("R20 E2E: el ultimo pago llega a Kafka real como UN registro del topico del pacto, con clave = periodo")
    void delPagoAKafka() throws Exception {
        var p = periodoCon(2);
        for (UUID o : p.obligaciones()) {
            pagar(o, p.ctx(), "500.00");
        }
        UUID filaId = dsl.fetchOne(
                        "SELECT id FROM aportes.evento_dominio WHERE tipo = ? AND agregado_id = ?", TIPO, p.periodoId())
                .get(0, UUID.class);

        var kafka = new KafkaTemplate<String, String>(new DefaultKafkaProducerFactory<>(Map.of(
                ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, BOOTSTRAP,
                ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class,
                ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, StringSerializer.class)));
        Relevo relevo = new Relevo(
                "aportes",
                dsl,
                kafka,
                new SimpleMeterRegistry(),
                10,
                Duration.ofSeconds(1),
                Duration.ofMinutes(5),
                Duration.ofSeconds(10));
        Instant limite = Instant.now().plus(Duration.ofSeconds(60));
        String estado = "";
        while (Instant.now().isBefore(limite) && !"PUBLICADO".equals(estado)) {
            relevo.relevar();
            estado = dsl.fetchOne("SELECT estado FROM aportes.evento_dominio WHERE id = ?", filaId)
                    .get(0, String.class);
        }
        assertThat(estado).isEqualTo("PUBLICADO");

        Properties props = new Properties();
        props.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, BOOTSTRAP);
        props.put(ConsumerConfig.GROUP_ID_CONFIG, "rev20-" + UUID.randomUUID());
        props.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class.getName());
        props.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class.getName());
        props.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        ConsumerRecord<String, String> registro = null;
        int vistos = 0;
        try (KafkaConsumer<String, String> consumidor = new KafkaConsumer<>(props)) {
            consumidor.subscribe(List.of(TEMA));
            Instant hasta = Instant.now().plus(Duration.ofSeconds(30));
            while (Instant.now().isBefore(hasta) && (registro == null || vistos < 1)) {
                for (var r : consumidor.poll(Duration.ofMillis(500))) {
                    vistos++;
                    registro = r;
                }
            }
            // Un poco mas, para ver que no llega un segundo aviso del mismo periodo.
            for (var r : consumidor.poll(Duration.ofSeconds(3))) {
                vistos++;
            }
        }
        assertThat(registro).as("registro en Kafka real").isNotNull();
        assertThat(vistos).as("un solo aviso del periodo en el topico").isEqualTo(1);
        assertThat(registro.key()).isEqualTo(p.periodoId().toString());

        Map<String, String> cabeceras = new LinkedHashMap<>();
        for (Header h : registro.headers()) {
            cabeceras.put(h.key(), new String(h.value(), StandardCharsets.UTF_8));
        }
        assertThat(cabeceras.get("event_id")).isEqualTo(filaId.toString());
        Map<String, Object> volcado = new LinkedHashMap<>();
        volcado.put("topic", registro.topic());
        volcado.put("key", registro.key());
        volcado.put("headers", cabeceras);
        volcado.put("value", registro.value());
        volcado.put("esperado", Map.of("periodoId", p.periodoId().toString(), "grupoId", p.grupoId().toString()));
        Path salida = Path.of("build", "rev20-registro.json");
        Files.createDirectories(salida.getParent());
        Files.writeString(salida, new ObjectMapper().writerWithDefaultPrettyPrinter().writeValueAsString(volcado));
    }
}
