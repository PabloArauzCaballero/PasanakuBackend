package bo.aportaya.cumplimiento.consumo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** El borde con Kafka de la constancia: lee su pacto, deja pasar las ajenas y rechaza la propia mal formada. */
class ConsumidorDeAvisosGuardadosKafkaTest {

    @Test
    @DisplayName("pacto con notificaciones · consumidor: lee el ejemplo entero")
    void pactoPropio() throws IOException {
        JsonNode pacto = pacto("notificaciones-cumplimiento-aviso-guardado");
        JsonNode ejemplo = pacto.path("ejemplo");

        var c = ConsumidorDeAvisosGuardadosKafka.leer(registro(ejemplo.toString()))
                .orElseThrow();

        assertThat(c.incidenteId()).hasToString(ejemplo.path("referenciaId").asText());
        assertThat(c.usuarioId()).hasToString(ejemplo.path("usuarioId").asText());
        assertThat(c.guardadoEn()).isEqualTo(ejemplo.path("guardadoEn").asText());
        assertThat(pacto.path("topico").asText()).isEqualTo("aportaya.notificaciones.aviso_guardado");
    }

    @Test
    @DisplayName("limite · la constancia que es de garantia se deja pasar")
    void ajena() throws IOException {
        String cuerpo =
                pacto("notificaciones-garantia-aviso-guardado").path("ejemplo").toString();
        assertThat(ConsumidorDeAvisosGuardadosKafka.leer(registro(cuerpo))).isEmpty();
    }

    @ParameterizedTest
    @CsvSource({"tipo,", "referenciaId,", "usuarioId,", "guardadoEn,", "referenciaId, x", "guardadoEn, ayer"})
    @DisplayName("invalido · sin un campo, o ilegible, va a la cola de fallos")
    void ilegible(String campo, String valor) throws IOException {
        ObjectNode cuerpo = pacto("notificaciones-cumplimiento-aviso-guardado")
                .path("ejemplo")
                .deepCopy();
        cuerpo.put(campo, valor);
        assertThatThrownBy(() -> ConsumidorDeAvisosGuardadosKafka.leer(registro(cuerpo.toString())))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private static ConsumerRecord<String, String> registro(String cuerpo) {
        var r = new ConsumerRecord<>("aportaya.notificaciones.aviso_guardado", 0, 0L, "clave", cuerpo);
        r.headers().add("event_id", UUID.randomUUID().toString().getBytes(StandardCharsets.UTF_8));
        r.headers().add("correlation_id", UUID.randomUUID().toString().getBytes(StandardCharsets.UTF_8));
        return r;
    }

    private static JsonNode pacto(String nombre) throws IOException {
        Path ruta = Path.of("").toAbsolutePath().resolve("../../contratos/pactos/" + nombre + ".json");
        return new ObjectMapper().readTree(Files.readString(ruta.normalize()));
    }
}
