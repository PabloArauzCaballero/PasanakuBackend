package bo.aportaya.entregas.consumo;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

/**
 * REV-20 · mitad CONSUMIDORA del E2E con Kafka real: toma el registro que aportes publico de verdad (lo vuelca
 * {@code CU21Rev20KafkaE2ETest} desde Kafka real) y lo pasa por el lector de produccion de
 * {@link ConsumidorDePeriodoRecaudadoKafka}. Arnes de la revision: solo corre con {@code REV20_REGISTRO} apuntando al
 * volcado.
 */
@EnabledIfEnvironmentVariable(named = "REV20_REGISTRO", matches = ".+")
class Rev20RegistroRealDeKafkaTest {

    @Test
    @DisplayName("R20 E2E: el registro REAL que publico aportes lo lee el consumidor de entregas sin rechazarlo")
    void elConsumidorLeeLoQuePublicoAportes() throws Exception {
        JsonNode v = new ObjectMapper().readTree(Files.readString(Path.of(System.getenv("REV20_REGISTRO"))));
        var registro = new ConsumerRecord<String, String>(
                v.get("topic").asText(), 0, 0L, v.get("key").asText(), v.get("value").asText());
        for (var h : v.get("headers").properties()) {
            registro.headers().add(h.getKey(), h.getValue().asText().getBytes(StandardCharsets.UTF_8));
        }

        var aviso = ConsumidorDePeriodoRecaudadoKafka.leer(registro);

        assertThat(registro.topic()).isEqualTo("aportaya.aportes.periodo_recaudado");
        assertThat(aviso.periodoId()).isEqualTo(UUID.fromString(v.get("esperado").get("periodoId").asText()));
        assertThat(aviso.grupoId()).isEqualTo(UUID.fromString(v.get("esperado").get("grupoId").asText()));
        assertThat(aviso.motivo()).isEqualTo("COMPLETO");
        assertThat(aviso.eventoId()).isEqualTo(UUID.fromString(v.get("headers").get("event_id").asText()));
        assertThat(aviso.correlationId()).isNotNull();
    }
}
