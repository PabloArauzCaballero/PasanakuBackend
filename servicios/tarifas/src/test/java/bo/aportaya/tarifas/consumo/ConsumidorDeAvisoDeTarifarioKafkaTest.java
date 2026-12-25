package bo.aportaya.tarifas.consumo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** La mitad consumidora de {@code notificaciones-tarifas-aviso-de-tarifario-guardado}. */
class ConsumidorDeAvisoDeTarifarioKafkaTest {

    private static JsonNode pacto() throws IOException {
        return new ObjectMapper()
                .readTree(Path.of(
                                "..",
                                "..",
                                "contratos",
                                "pactos",
                                "notificaciones-tarifas-aviso-de-tarifario-guardado.json")
                        .toFile());
    }

    private static ConsumerRecord<String, String> registro(JsonNode carga) {
        var r = new ConsumerRecord<>("tema", 0, 0L, "clave", carga.toString());
        r.headers().add("correlation_id", UUID.randomUUID().toString().getBytes(StandardCharsets.UTF_8));
        return r;
    }

    @Test
    @DisplayName("pacto: se lee el ejemplo, y se escucha el topico del pacto")
    void ejemplo() throws Exception {
        var aviso = ConsumidorDeAvisoDeTarifarioKafka.leer(registro(pacto().path("ejemplo")));

        assertThat(aviso.tarifarioId()).isEqualTo(UUID.fromString("e1500000-0000-4000-8000-000000000001"));
        assertThat(aviso.guardadoEn()).isEqualTo(OffsetDateTime.parse("2026-12-28T14:00:00.123456Z"));
        assertThat(aviso.guardados()).isEqualTo(1200);
        assertThat(ConsumidorDeAvisoDeTarifarioKafka.class
                        .getMethod("alRecibir", ConsumerRecord.class)
                        .getAnnotation(org.springframework.kafka.annotation.KafkaListener.class)
                        .topics())
                .containsExactly(pacto().path("topico").asText());
    }

    @ParameterizedTest(name = "invalido: {0} = {1} va directo a la cola muerta")
    @CsvSource({
        "tarifarioId, no-es-un-id",
        "guardadoEn, 28/12/2026",
        "guardadoEn, 2026-12-28T14:00:00",
        "destinatarios, muchos",
        "destinatarios, -1",
        "destinatarios, 0",
        "guardados, 1199",
        "guardados, 1201",
        "guardados, ''"
    })
    void invalido(String campo, String valor) throws IOException {
        ObjectNode carga = pacto().path("ejemplo").deepCopy();
        carga.put(campo, valor);
        assertThatThrownBy(() -> ConsumidorDeAvisoDeTarifarioKafka.leer(registro(carga)))
                .isInstanceOf(IllegalArgumentException.class);
        carga.remove(campo);
        assertThatThrownBy(() -> ConsumidorDeAvisoDeTarifarioKafka.leer(registro(carga)))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
