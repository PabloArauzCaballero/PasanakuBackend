package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.serialization.StringSerializer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * Condicion 106 · el proceso entero con un broker y una PostgreSQL reales y el rol {@code svc_nucleo_financiero}. No cubre a
 * {@code cumplimiento} real: el aviso se publica con la forma de su pacto.
 */
@DirtiesContext
class CU02DiligenciasElevadasKafkaTest extends BaseDeNivelDeDiligencia {

    private static final String TOPICO = "aportaya.cumplimiento.diligencia_elevada";

    /** El registro lee {@code broker} recien al armar el contexto, que es despues de esto. */
    @DynamicPropertySource
    static void brokerReal(DynamicPropertyRegistry registro) {
        broker = BaseDePrueba.kafka().getBootstrapServers();
    }

    @AfterAll
    static void sinBroker() {
        broker = "localhost:9092";
    }

    private static ProducerRecord<String, String> aviso(UUID evento, UUID usuario, String nivel, String elevadaEn) {
        String campo = elevadaEn == null ? "" : ",\"elevadaEn\":\"" + elevadaEn + "\"";
        var r = new ProducerRecord<>(
                TOPICO,
                UUID.randomUUID().toString(),
                "{\"usuarioId\":\"%s\",\"nivel\":\"%s\",\"nivelRiesgo\":\"MEDIO\"%s}".formatted(usuario, nivel, campo));
        r.headers().add("event_id", evento.toString().getBytes(StandardCharsets.UTF_8));
        r.headers().add("correlation_id", UUID.randomUUID().toString().getBytes(StandardCharsets.UTF_8));
        r.headers().add("occurred_at", "2026-12-20T12:00:00Z".getBytes(StandardCharsets.UTF_8));
        return r;
    }

    private static int consumidos(UUID evento) {
        return dslFixtura
                .fetchOne("SELECT count(*)::int FROM nucleo_financiero.evento_consumido WHERE id_evento = ?", evento)
                .get(0, Integer.class);
    }

    /** Espera por condicion, no por tiempo fijo (regla 80.3.4). */
    private static void esperar(UUID evento) throws InterruptedException {
        long hasta = System.nanoTime() + Duration.ofSeconds(60).toNanos();
        while (consumidos(evento) == 0) {
            assertThat(System.nanoTime()).as("se consume el aviso").isLessThan(hasta);
            TimeUnit.MILLISECONDS.sleep(200);
        }
    }

    @Test
    @DisplayName(
            "reintento: por Kafka real, repetido, mas otro anterior sin fecha: cambia una vez y opera sobre el tope viejo")
    void puntaAPunta() throws Exception {
        assertThat(recargar("400.00")).isEqualTo(422);
        UUID evento = UUID.randomUUID();
        UUID anterior = UUID.randomUUID();

        try (var productor = new KafkaProducer<String, String>(Map.of(
                ProducerConfig.BOOTSTRAP_SERVERS_CONFIG,
                BaseDePrueba.kafka().getBootstrapServers(),
                ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG,
                StringSerializer.class,
                ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG,
                StringSerializer.class))) {
            productor.send(aviso(evento, ana, "ESTANDAR", LUNES.toString())).get(30, TimeUnit.SECONDS);
            productor.send(aviso(evento, ana, "ESTANDAR", LUNES.toString())).get(30, TimeUnit.SECONDS);
            esperar(evento);
            productor.send(aviso(anterior, ana, "REFORZADA", null)).get(30, TimeUnit.SECONDS);
            esperar(anterior);
        }

        assertThat(rastro(deAna)).containsExactly("SIMPLIFICADA>ESTANDAR");
        assertThat(recargar("400.00")).isEqualTo(201);
    }
}
