package bo.aportaya.garantia.consumo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.garantia.dominio.CambioDeAcceso.Acceso;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

/** R-GAR-22 · el borde con Kafka de {@code identidad.cuenta_restringida}: lee el pacto y rechaza lo que no puede leer. */
class ConsumidorDeAccesosKafkaTest {

    private static final String PACTO = "contratos/pactos/identidad-garantia-cuenta-restringida.json";

    private static ConsumerRecord<String, String> registro(String cuerpo) {
        var r = new ConsumerRecord<>("aportaya.identidad.cuenta_restringida", 0, 0L, "clave", cuerpo);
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
    @DisplayName("pacto con identidad · consumidor: lee el ejemplo entero")
    void pacto_() throws IOException {
        JsonNode ejemplo = pacto().path("ejemplo");
        var c = ConsumidorDeAccesosKafka.leer(registro(ejemplo.toString()));
        assertThat(c.usuarioId().toString()).isEqualTo(ejemplo.path("usuarioId").asText());
        assertThat(c.acceso()).isEqualTo(Acceso.NINGUNO);
        assertThat(c.desde()).isEqualTo(ejemplo.path("desde").asText());
        assertThat(pacto().path("topico").asText()).isEqualTo("aportaya.identidad.cuenta_restringida");
    }

    @ParameterizedTest
    @EnumSource(Acceso.class)
    @DisplayName("limite · los tres accesos del pacto se leen, y un campo de mas no molesta")
    void limites(Acceso acceso) throws IOException {
        ObjectNode cuerpo = (ObjectNode) pacto().path("ejemplo").deepCopy();
        cuerpo.put("acceso", acceso.name()).put("otro", "x");
        assertThat(ConsumidorDeAccesosKafka.leer(registro(cuerpo.toString())).acceso())
                .isEqualTo(acceso);
    }

    @ParameterizedTest
    @ValueSource(strings = {"usuarioId", "acceso", "desde"})
    @DisplayName("rechaza: un campo exigido que falta o no se entiende")
    void campoInvalido(String campo) throws IOException {
        ObjectNode sin = (ObjectNode) pacto().path("ejemplo").deepCopy();
        ObjectNode ilegible = sin.deepCopy();
        sin.remove(campo);
        ilegible.put(campo, "ayer");
        for (var cuerpo : List.of(sin.toString(), ilegible.toString(), "[]", "no es json")) {
            assertThatThrownBy(() -> ConsumidorDeAccesosKafka.leer(registro(cuerpo)))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }
}
