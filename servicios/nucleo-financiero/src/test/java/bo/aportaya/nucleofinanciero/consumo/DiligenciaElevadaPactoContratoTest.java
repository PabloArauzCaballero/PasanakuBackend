package bo.aportaya.nucleofinanciero.consumo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** La mitad consumidora de {@code contratos/pactos/cumplimiento-nucleo-financiero-diligencia-elevada.json}. */
class DiligenciaElevadaPactoContratoTest {

    private static final ObjectMapper JSON = new ObjectMapper();

    private static JsonNode pacto() throws IOException {
        String archivo = "contratos/pactos/cumplimiento-nucleo-financiero-diligencia-elevada.json";
        Path p = Path.of("").toAbsolutePath();
        while (p != null && !Files.isRegularFile(p.resolve(archivo))) {
            p = p.getParent();
        }
        assertThat(p).as("el pacto existe").isNotNull();
        return JSON.readTree(Files.readString(p.resolve(archivo), StandardCharsets.UTF_8));
    }

    private static ConsumerRecord<String, String> registro(JsonNode pacto, JsonNode cuerpo) {
        var r = new ConsumerRecord<>(
                pacto.get("topico").asText(), 0, 0L, UUID.randomUUID().toString(), cuerpo.toString());
        r.headers().add("event_id", UUID.randomUUID().toString().getBytes(StandardCharsets.UTF_8));
        r.headers().add("correlation_id", UUID.randomUUID().toString().getBytes(StandardCharsets.UTF_8));
        r.headers().add("occurred_at", "2026-12-24T09:30:00Z".getBytes(StandardCharsets.UTF_8));
        return r;
    }

    @Test
    @DisplayName("correcto: el ejemplo del pacto se lee tal cual, con la fecha de la decision")
    void ejemplo() throws IOException {
        var pacto = pacto();
        var ejemplo = pacto.get("ejemplo");

        var d = ConsumidorDeDiligenciasElevadasKafka.leer(registro(pacto, ejemplo));

        assertThat(d.usuarioId()).hasToString(ejemplo.get("usuarioId").asText());
        assertThat(d.nivel()).isEqualTo(ejemplo.get("nivel").asText());
        assertThat(d.decididaEn())
                .isEqualTo(OffsetDateTime.parse(ejemplo.get("elevadaEn").asText()));
    }

    @Test
    @DisplayName("limite: cada nivel del pacto se acepta sin traducir; un evento anterior a la fecha usa la del sobre")
    void nivelesYFecha() throws IOException {
        var pacto = pacto();
        for (String nivel : pacto.get("campos").get("nivel").asText().split(" \\| ")) {
            ObjectNode cuerpo = pacto.get("ejemplo").deepCopy();
            cuerpo.put("nivel", nivel).remove("elevadaEn");

            var d = ConsumidorDeDiligenciasElevadasKafka.leer(registro(pacto, cuerpo));

            assertThat(d.nivel()).isEqualTo(nivel);
            assertThat(d.decididaEn()).isEqualTo(OffsetDateTime.parse("2026-12-24T09:30:00Z"));
        }
    }

    @Test
    @DisplayName("invalido: sin un campo exigido, con una fecha ilegible o con un nivel ajeno se rechaza")
    void invalido() throws IOException {
        var pacto = pacto();
        for (var campo : pacto.get("consumidorExige")) {
            ObjectNode sin = pacto.get("ejemplo").deepCopy();
            sin.remove(campo.asText());
            assertThatThrownBy(() -> ConsumidorDeDiligenciasElevadasKafka.leer(registro(pacto, sin)))
                    .as(campo.asText())
                    .isInstanceOf(IllegalArgumentException.class);
        }
        ObjectNode fecha = pacto.get("ejemplo").deepCopy();
        fecha.put("elevadaEn", "ayer");
        assertThatThrownBy(() -> ConsumidorDeDiligenciasElevadasKafka.leer(registro(pacto, fecha)))
                .isInstanceOf(java.time.format.DateTimeParseException.class);
        ObjectNode ajeno = pacto.get("ejemplo").deepCopy();
        ajeno.put("nivel", "INTERMEDIO");
        assertThatThrownBy(() -> ConsumidorDeDiligenciasElevadasKafka.leer(registro(pacto, ajeno)))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
