package bo.aportaya.cumplimiento.consumo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** El borde con Kafka de {@code tarifas.devolucion_rechazada} en cumplimiento, sin broker, contra el pacto. */
class ConsumidorDeDevolucionesRechazadasKafkaTest {

    private static final String TEMA = "aportaya.tarifas.devolucion_rechazada";

    private static JsonNode pacto() throws Exception {
        Path p = Path.of("").toAbsolutePath();
        while (!Files.isDirectory(p.resolve("contratos/pactos"))) {
            p = p.getParent();
        }
        return new ObjectMapper()
                .readTree(
                        Files.readString(p.resolve("contratos/pactos/tarifas-cumplimiento-devolucion-rechazada.json")));
    }

    private static ConsumerRecord<String, String> registro(String cuerpo) {
        var r = new ConsumerRecord<>(TEMA, 0, 0L, "clave", cuerpo);
        r.headers().add("event_id", UUID.randomUUID().toString().getBytes(StandardCharsets.UTF_8));
        r.headers().add("correlation_id", UUID.randomUUID().toString().getBytes(StandardCharsets.UTF_8));
        return r;
    }

    @Test
    @DisplayName("pacto con tarifas · consumidor: lee el ejemplo entero, y un campo de mas no molesta")
    void pactoConTarifas() throws Exception {
        assertThat(pacto().path("topico").asText()).isEqualTo(TEMA);
        ObjectNode ejemplo = pacto().path("ejemplo").deepCopy();
        ejemplo.put("otro", 1);

        var e = ConsumidorDeDevolucionesRechazadasKafka.leer(registro(ejemplo.toString()));

        assertThat(e.devolucionId()).hasToString(ejemplo.path("devolucionId").asText());
        assertThat(e.reclamoId()).hasToString(ejemplo.path("reclamoId").asText());
        assertThat(e.motivo()).isEqualTo("RECLAMO_PROCEDENTE");
        assertThat(e.retirada()).isFalse();
    }

    @Test
    @DisplayName("rechaza un aviso al que le falta cualquiera de los campos que exige, o ilegible")
    void incompleto() throws Exception {
        for (JsonNode campo : pacto().path("consumidorExige")) {
            ObjectNode sin = pacto().path("ejemplo").deepCopy();
            sin.remove(campo.asText());
            assertThatThrownBy(() -> ConsumidorDeDevolucionesRechazadasKafka.leer(registro(sin.toString())))
                    .as(campo.asText())
                    .isInstanceOf(IllegalArgumentException.class);
        }
        for (String malo : new String[] {"[]", "{", "null"}) {
            assertThatThrownBy(() -> ConsumidorDeDevolucionesRechazadasKafka.leer(registro(malo)))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }
}
