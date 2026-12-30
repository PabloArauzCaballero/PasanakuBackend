package bo.aportaya.aportes.consumo;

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

/** El borde con Kafka del cierre, sin broker, contra los ejemplos de sus dos pactos. */
class ConsumidorDelCierreDeAportesKafkaTest {

    private static JsonNode pacto(String cual) throws IOException {
        String archivo = "contratos/pactos/nucleo-financiero-aportes-" + cual + ".json";
        Path p = Path.of("").toAbsolutePath();
        while (p != null && !Files.isRegularFile(p.resolve(archivo))) {
            p = p.getParent();
        }
        assertThat(p).as("el pacto existe").isNotNull();
        return new ObjectMapper().readTree(Files.readString(p.resolve(archivo), StandardCharsets.UTF_8));
    }

    private static ConsumerRecord<String, String> registro(JsonNode pacto, String cuerpo) {
        var r = new ConsumerRecord<>(pacto.path("topico").asText(), 0, 0L, "clave", cuerpo);
        for (JsonNode cabecera : pacto.path("cabeceras")) {
            r.headers().add(cabecera.asText(), UUID.randomUUID().toString().getBytes(StandardCharsets.UTF_8));
        }
        return r;
    }

    @Test
    @DisplayName("pacto · correcto: entiende los ejemplos de los dos avisos")
    void correcto() throws IOException {
        var cerrado = pacto("aporte-cerrado");
        assertThat(ConsumidorDelCierreDeAportesKafka.cerrado(
                                registro(cerrado, cerrado.path("ejemplo").toString()))
                        .pagoId())
                .hasToString(cerrado.path("ejemplo").path("pagoId").asText());
        var rechazado = pacto("reembolso-rechazado");
        var leido = ConsumidorDelCierreDeAportesKafka.rechazado(
                registro(rechazado, rechazado.path("ejemplo").toString()));
        assertThat(leido.reembolsoId())
                .hasToString(rechazado.path("ejemplo").path("reembolsoId").asText());
        assertThat(leido.motivo()).isEqualTo("APORTE_YA_DEVUELTO");
    }

    @Test
    @DisplayName("pacto · limite: el aporte cerrado sin motivo es el de siempre, y con motivo se respeta")
    void motivoDelCierre() throws IOException {
        var pacto = pacto("aporte-cerrado");
        var sin = ((ObjectNode) pacto.path("ejemplo").deepCopy());
        assertThat(ConsumidorDelCierreDeAportesKafka.cerrado(registro(pacto, sin.toString()))
                        .motivo())
                .isEqualTo("APORTE_YA_DEVUELTO");
        sin.put("motivo", "APORTE_EN_RESTITUCION");
        assertThat(ConsumidorDelCierreDeAportesKafka.cerrado(registro(pacto, sin.toString()))
                        .motivo())
                .isEqualTo("APORTE_EN_RESTITUCION");
    }

    @Test
    @DisplayName("pacto · correcto: entiende la confirmacion del libro, y sin un campo exigido la rechaza")
    void aplicado() throws IOException {
        var pacto = pacto("reembolso-aplicado");
        var leido = ConsumidorDelCierreDeAportesKafka.aplicado(
                registro(pacto, pacto.path("ejemplo").toString()));
        assertThat(leido.reembolsoId())
                .hasToString(pacto.path("ejemplo").path("reembolsoId").asText());
        for (JsonNode campo : pacto.path("consumidorExige")) {
            var sin = ((ObjectNode) pacto.path("ejemplo").deepCopy()).without(campo.asText());
            assertThatThrownBy(() -> ConsumidorDelCierreDeAportesKafka.aplicado(registro(pacto, sin.toString())))
                    .as(campo.asText())
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Test
    @DisplayName("pacto · invalido: sin un campo exigido, sin cabeceras o ilegible se rechaza, no se ignora")
    void invalido() throws IOException {
        var pacto = pacto("reembolso-rechazado");
        for (JsonNode campo : pacto.path("consumidorExige")) {
            var sin = ((ObjectNode) pacto.path("ejemplo").deepCopy()).without(campo.asText());
            assertThatThrownBy(() -> ConsumidorDelCierreDeAportesKafka.rechazado(registro(pacto, sin.toString())))
                    .as(campo.asText())
                    .isInstanceOf(IllegalArgumentException.class);
        }
        assertThatThrownBy(() -> ConsumidorDelCierreDeAportesKafka.cerrado(registro(pacto, "no es json")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ConsumidorDelCierreDeAportesKafka.cerrado(new ConsumerRecord<>(
                        "t", 0, 0L, "c", pacto.path("ejemplo").toString())))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
