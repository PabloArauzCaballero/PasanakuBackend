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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * Condicion 125 · el proceso entero con un broker y una PostgreSQL reales y el rol {@code svc_nucleo_financiero}. No cubre a
 * {@code cumplimiento} real: el aviso se publica con la forma de su pacto.
 */
@DirtiesContext
class CU11SalidasDePersonaKafkaTest extends BaseConRolReal {

    /** El registro lee {@code broker} recien al armar el contexto, que es despues de esto. */
    @DynamicPropertySource
    static void brokerReal(DynamicPropertyRegistry registro) {
        broker = BaseDePrueba.kafka().getBootstrapServers();
    }

    @AfterAll
    static void sinBroker() {
        broker = "localhost:9092";
    }

    private static ProducerRecord<String, String> aviso(
            String origen, UUID evento, UUID usuario, boolean habilitadas, String cuando) {
        var r = new ProducerRecord<>(
                "aportaya." + origen + ".salidas_actualizadas",
                UUID.randomUUID().toString(),
                "{\"usuarioId\":\"%s\",\"habilitadas\":%s,\"decididaEn\":\"%s\"}"
                        .formatted(usuario, habilitadas, cuando));
        r.headers().add("event_id", evento.toString().getBytes(StandardCharsets.UTF_8));
        r.headers().add("correlation_id", UUID.randomUUID().toString().getBytes(StandardCharsets.UTF_8));
        r.headers().add("occurred_at", cuando.getBytes(StandardCharsets.UTF_8));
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

    @ParameterizedTest(name = "reintento: decide {0}")
    @ValueSource(strings = {"cumplimiento", "identidad"})
    @DisplayName(
            "reintento: por Kafka real, repetido: el retiro por HTTP se rechaza; al levantarse, el mismo pedido sale")
    void puntaAPunta(String origen) throws Exception {
        UUID destino = cuentaDeCobroLista();
        UUID frena = UUID.randomUUID();
        UUID levanta = UUID.randomUUID();
        UUID clave = UUID.randomUUID();

        try (var productor = new KafkaProducer<String, String>(Map.of(
                ProducerConfig.BOOTSTRAP_SERVERS_CONFIG,
                BaseDePrueba.kafka().getBootstrapServers(),
                ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG,
                StringSerializer.class,
                ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG,
                StringSerializer.class))) {
            productor
                    .send(aviso(origen, frena, persona, false, "2026-12-24T12:00:00Z"))
                    .get(30, TimeUnit.SECONDS);
            productor
                    .send(aviso(origen, frena, persona, false, "2026-12-24T12:00:00Z"))
                    .get(30, TimeUnit.SECONDS);
            esperar(frena);
            var frenado = retirar(destino, "100.00", clave, evidencia(destino, "100.00", clave));
            assertThat(frenado.estado()).as(frenado.crudo()).isEqualTo(422);
            assertThat(frenado.json().path("codigo").asText()).isEqualTo("AP-CU11-22");
            assertThat(frenado.crudo().toLowerCase(java.util.Locale.ROOT))
                    .doesNotContain("lista", "cumplimiento", "coincid", "uif");

            productor
                    .send(aviso(origen, levanta, persona, true, "2026-12-24T13:00:00Z"))
                    .get(30, TimeUnit.SECONDS);
            esperar(levanta);
            var sale = retirar(destino, "100.00", clave, evidencia(destino, "100.00", clave));
            assertThat(sale.estado()).as(sale.crudo()).isEqualTo(201);
        }
    }
}
