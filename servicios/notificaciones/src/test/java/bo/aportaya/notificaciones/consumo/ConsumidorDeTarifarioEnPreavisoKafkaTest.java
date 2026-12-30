package bo.aportaya.notificaciones.consumo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.Test;

/** La mitad consumidora de {@code tarifas-notificaciones-tarifario-en-preaviso}. */
class ConsumidorDeTarifarioEnPreavisoKafkaTest {

    private static ConsumerRecord<String, String> mensaje(String cuerpo, boolean conCorrelacion) {
        var registro = new ConsumerRecord<>("aportaya.tarifas.tarifario_en_preaviso", 0, 0L, "k", cuerpo);
        if (conCorrelacion) {
            registro.headers()
                    .add("correlation_id", UUID.randomUUID().toString().getBytes(StandardCharsets.UTF_8));
        }
        return registro;
    }

    @Test
    void leeElEjemploDelPacto() throws IOException {
        var ejemplo = new ObjectMapper()
                .readTree(
                        Path.of("..", "..", "contratos", "pactos", "tarifas-notificaciones-tarifario-en-preaviso.json")
                                .toFile())
                .path("ejemplo")
                .toString();

        var leido = ConsumidorDeTarifarioEnPreavisoKafka.leer(mensaje(ejemplo, true));

        assertThat(leido.diasPreaviso()).isEqualTo(30);
        assertThat(leido.seAvisa()).isTrue();
    }

    @Test
    void loIlegibleSeRechaza() {
        var valido = "{\"tarifarioId\":\"" + UUID.randomUUID()
                + "\",\"entraEnVigencia\":\"2027-01-27T14:00:00Z\",\"diasPreaviso\":\"30\"}";
        for (var registro : List.of(
                mensaje(valido, false),
                mensaje("no es json", true),
                mensaje(valido.replace("\"30\"", "30"), true),
                mensaje(valido.replace("\"30\"", "\"-1\""), true),
                mensaje(null, true))) {
            assertThatThrownBy(() -> ConsumidorDeTarifarioEnPreavisoKafka.leer(registro))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }
}
