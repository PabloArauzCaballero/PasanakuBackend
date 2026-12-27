package bo.aportaya.notificaciones.consumo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** El lado consumidor del pacto {@code auditoria-notificaciones-umbral-cruzado}. */
class ConsumidorDeUmbralCruzadoTest {

    private static final ObjectMapper JSON = new ObjectMapper();

    private static JsonNode pacto() throws IOException {
        Path dir = Path.of("").toAbsolutePath();
        while (dir != null && !Files.isDirectory(dir.resolve("contratos/pactos"))) {
            dir = dir.getParent();
        }
        assertThat(dir).as("contratos/pactos").isNotNull();
        return JSON.readTree(
                Files.readString(dir.resolve("contratos/pactos/auditoria-notificaciones-umbral-cruzado.json")));
    }

    private static ConsumerRecord<String, String> mensaje(String valor) {
        var r = new ConsumerRecord<>(ConsumidorDeUmbralCruzadoKafka.TEMA, 0, 0L, "clave", valor);
        r.headers().add("correlation_id", UUID.randomUUID().toString().getBytes(StandardCharsets.UTF_8));
        return r;
    }

    @Test
    @DisplayName("lee el ejemplo del pacto, en su topico")
    void leeElPacto() throws IOException {
        JsonNode pacto = pacto();
        var aviso =
                ConsumidorDeUmbralCruzadoKafka.leer(mensaje(pacto.get("ejemplo").toString()));

        assertThat(ConsumidorDeUmbralCruzadoKafka.TEMA)
                .isEqualTo(pacto.get("topico").asText());
        assertThat(aviso.personaId().toString())
                .isEqualTo(pacto.at("/ejemplo/personaId").asText());
        assertThat(aviso.codigo()).isEqualTo("TASA_MORA");
        assertThat(aviso.nombre()).isEqualTo("Tasa de mora");
        assertThat(aviso.requiereAlguno()).containsExactly("AUDITOR_INTERNO", "TABLERO_RIESGOS_VER");
    }

    @Test
    @DisplayName("rechaza otra version, sin persona, sin codigo, sin nombre, sin permisos o que no es JSON")
    void rechazaLoAjeno() throws IOException {
        String bueno = pacto().get("ejemplo").toString();
        for (String malo : List.of(
                bueno.replace("\"version\":\"1\"", "\"version\":\"2\""),
                bueno.replace("personaId", "persona"),
                bueno.replace("\"codigo\"", "\"otro\""),
                bueno.replace("\"nombre\"", "\"otro\""),
                bueno.replace("\"requiereAlguno\"", "\"otro\""),
                "no es json")) {
            assertThatThrownBy(() -> ConsumidorDeUmbralCruzadoKafka.leer(mensaje(malo)))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }
}
