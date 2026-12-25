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
import java.util.List;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** La mitad CONSUMIDORA del pacto {@code contratos/pactos/garantia-aportes-atraso-desestimado.json}. */
class PactoAtrasoDesestimadoTest {

    private static final String PACTO = "contratos/pactos/garantia-aportes-atraso-desestimado.json";

    private static JsonNode pacto() throws IOException {
        Path p = Path.of("").toAbsolutePath();
        while (p != null && !Files.isRegularFile(p.resolve(PACTO))) {
            p = p.getParent();
        }
        assertThat(p).as("el pacto existe").isNotNull();
        return new ObjectMapper().readTree(Files.readString(p.resolve(PACTO), StandardCharsets.UTF_8));
    }

    private static ConsumerRecord<String, String> registro(String cuerpo, String... cabeceras) throws IOException {
        var r = new ConsumerRecord<>(pacto().get("topico").asText(), 0, 0L, "clave", cuerpo);
        for (String c : cabeceras) {
            r.headers().add(c, UUID.randomUUID().toString().getBytes(StandardCharsets.UTF_8));
        }
        return r;
    }

    @Test
    @DisplayName("correcto · lee la cuota y la persona del ejemplo del pacto")
    void lee() throws IOException {
        JsonNode ejemplo = pacto().get("ejemplo");

        var atraso =
                ConsumidorDeAtrasosDesestimadosKafka.leer(registro(ejemplo.toString(), "event_id", "correlation_id"));

        assertThat(atraso.obligacionId())
                .hasToString(ejemplo.get("obligacionId").asText());
        assertThat(atraso.usuarioId()).hasToString(ejemplo.get("usuarioId").asText());
    }

    @Test
    @DisplayName("invalido · sin un campo exigido, sin cabeceras o ilegible se rechaza, no se ignora")
    void loIncompletoSeRechaza() throws IOException {
        var malos = new java.util.ArrayList<ConsumerRecord<String, String>>();
        for (JsonNode exigido : pacto().get("consumidorExige")) {
            ObjectNode sin = pacto().get("ejemplo").deepCopy();
            sin.remove(exigido.asText());
            malos.add(registro(sin.toString(), "event_id", "correlation_id"));
        }
        malos.add(registro(pacto().get("ejemplo").toString(), "correlation_id"));
        malos.add(registro(pacto().get("ejemplo").toString(), "event_id"));
        malos.addAll(List.of(registro("no es json", "event_id", "correlation_id"), registro("[]", "event_id")));
        for (var malo : malos) {
            assertThatThrownBy(() -> ConsumidorDeAtrasosDesestimadosKafka.leer(malo))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }
}
