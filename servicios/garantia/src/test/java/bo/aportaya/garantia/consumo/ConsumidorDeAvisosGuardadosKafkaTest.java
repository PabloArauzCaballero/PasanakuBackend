package bo.aportaya.garantia.consumo;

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
import org.junit.jupiter.params.provider.ValueSource;

/** R-GAR-21 · el borde con Kafka de {@code notificaciones.aviso_guardado}: lee el pacto y rechaza lo que no puede leer. */
class ConsumidorDeAvisosGuardadosKafkaTest {

    private static final String PACTO = "contratos/pactos/notificaciones-garantia-aviso-guardado.json";

    private static ConsumerRecord<String, String> registro(String cuerpo) {
        var r = new ConsumerRecord<>("aportaya.notificaciones.aviso_guardado", 0, 0L, "clave", cuerpo);
        r.headers().add("event_id", UUID.randomUUID().toString().getBytes(StandardCharsets.UTF_8));
        r.headers().add("correlation_id", UUID.randomUUID().toString().getBytes(StandardCharsets.UTF_8));
        return r;
    }

    private static JsonNode pacto() throws IOException {
        Path raiz = Path.of("").toAbsolutePath();
        while (raiz != null && !Files.isRegularFile(raiz.resolve(PACTO))) {
            raiz = raiz.getParent();
        }
        assertThat(raiz).as("el pacto esta en el repositorio").isNotNull();
        return new ObjectMapper().readTree(Files.readString(raiz.resolve(PACTO), StandardCharsets.UTF_8));
    }

    @Test
    @DisplayName("pacto con notificaciones · consumidor: lee el ejemplo entero")
    void pacto_() throws IOException {
        JsonNode ejemplo = pacto().path("ejemplo");
        var a = ConsumidorDeAvisosGuardadosKafka.leer(registro(ejemplo.toString()))
                .orElseThrow();
        assertThat(a.tipo().name()).isEqualTo(ejemplo.path("tipo").asText());
        assertThat(a.expedienteId().toString())
                .isEqualTo(ejemplo.path("referenciaId").asText());
        assertThat(a.usuarioId().toString()).isEqualTo(ejemplo.path("usuarioId").asText());
        assertThat(a.guardadoEn()).isEqualTo(ejemplo.path("guardadoEn").asText());
        assertThat(a.fechaLimite()).isPresent();
        assertThat(pacto().path("topico").asText()).isEqualTo("aportaya.notificaciones.aviso_guardado");
    }

    @Test
    @DisplayName("limite · sin fechaLimite se lee igual, y un aviso de otra cosa se deja pasar")
    void limites() throws IOException {
        ObjectNode cuerpo = (ObjectNode) pacto().path("ejemplo").deepCopy();
        cuerpo.remove("fechaLimite");
        assertThat(ConsumidorDeAvisosGuardadosKafka.leer(registro(cuerpo.toString()))
                        .orElseThrow()
                        .fechaLimite())
                .isEmpty();
        assertThat(ConsumidorDeAvisosGuardadosKafka.leer(registro("{\"tipo\":\"EXPEDIENTE_FIRME\"}")))
                .isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"tipo", "referenciaId", "usuarioId", "guardadoEn"})
    @DisplayName("rechaza: un aviso al que le falta un campo exigido no se lee")
    void faltaUnCampo(String campo) throws IOException {
        ObjectNode cuerpo = (ObjectNode) pacto().path("ejemplo").deepCopy();
        cuerpo.remove(campo);
        assertThatThrownBy(() -> ConsumidorDeAvisosGuardadosKafka.leer(registro(cuerpo.toString())))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"guardadoEn", "referenciaId", "fechaLimite"})
    @DisplayName("rechaza: una fecha o un id ilegibles")
    void campoIlegible(String campo) throws IOException {
        ObjectNode cuerpo = (ObjectNode) pacto().path("ejemplo").deepCopy();
        cuerpo.put(campo, "ayer");
        assertThatThrownBy(() -> ConsumidorDeAvisosGuardadosKafka.leer(registro(cuerpo.toString())))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
