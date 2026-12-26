package bo.aportaya.garantia.consumo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** El borde con Kafka de {@code nucleo_financiero.reembolso_aplicado} en garantia, sin broker. */
class ConsumidorDeReembolsosAplicadosKafkaTest {

    private static ConsumerRecord<String, String> registro(String cuerpo) {
        var r = new ConsumerRecord<>("aportaya.nucleo_financiero.reembolso_aplicado", 0, 0L, "clave", cuerpo);
        r.headers().add("event_id", UUID.randomUUID().toString().getBytes(StandardCharsets.UTF_8));
        r.headers().add("correlation_id", UUID.randomUUID().toString().getBytes(StandardCharsets.UTF_8));
        return r;
    }

    private static final String CUERPO =
            """
            {"transaccionOriginalId":"%s","transaccionDevolucionId":"%s","grupoId":"%s","montoOriginal":"25.00",
             "monto":"%s","moneda":"%s","destino":"FONDO_GARANTIA"}
            """;

    private static String cuerpo(String monto, String moneda) {
        return CUERPO.formatted(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), monto, moneda);
    }

    @Test
    @DisplayName(
            "limite: devolver exactamente lo cobrado se lee; un centavo mas, cero o una moneda desconocida se rechazan")
    void importes() {
        assertThat(ConsumidorDeReembolsosAplicadosKafka.leer(registro(cuerpo("25.00", "BOB")))
                        .monto()
                        .toString())
                .isEqualTo("25.00");
        for (String malo : new String[] {cuerpo("25.01", "BOB"), cuerpo("0.00", "BOB"), cuerpo("5.00", "XXX")}) {
            assertThatThrownBy(() -> ConsumidorDeReembolsosAplicadosKafka.leer(registro(malo)))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Test
    @DisplayName(
            "pacto con nucleo-financiero · consumidor: lee el ejemplo de reembolso_aplicado y exige cada campo que declara")
    void pactoConNucleo() throws IOException {
        JsonNode pacto = pacto("contratos/pactos/nucleo-financiero-garantia-reembolso-aplicado.json");
        JsonNode ejemplo = pacto.path("ejemplo");

        var e = ConsumidorDeReembolsosAplicadosKafka.leer(registro(ejemplo.toString()));

        assertThat(e.transaccionOriginalId().toString())
                .isEqualTo(ejemplo.path("transaccionOriginalId").asText());
        assertThat(e.transaccionDevolucionId().toString())
                .isEqualTo(ejemplo.path("transaccionDevolucionId").asText());
        assertThat(e.grupoId().toString()).isEqualTo(ejemplo.path("grupoId").asText());
        assertThat(e.montoOriginal().toString())
                .isEqualTo(ejemplo.path("montoOriginal").asText());
        assertThat(e.monto().toString()).isEqualTo(ejemplo.path("monto").asText());
        for (JsonNode campo : pacto.path("consumidorExige")) {
            com.fasterxml.jackson.databind.node.ObjectNode sin = ejemplo.deepCopy();
            sin.remove(campo.asText());
            assertThatThrownBy(() -> ConsumidorDeReembolsosAplicadosKafka.leer(registro(sin.toString())))
                    .as("sin " + campo.asText())
                    .hasMessageContaining(campo.asText());
        }
        assertThat(pacto.path("topico").asText()).isEqualTo("aportaya.nucleo_financiero.reembolso_aplicado");
    }

    private static JsonNode pacto(String archivo) throws IOException {
        Path raiz = Path.of("").toAbsolutePath();
        while (raiz != null && !Files.isRegularFile(raiz.resolve(archivo))) {
            raiz = raiz.getParent();
        }
        return new ObjectMapper().readTree(Files.readString(raiz.resolve(archivo), StandardCharsets.UTF_8));
    }
}
