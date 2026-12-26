package bo.aportaya.cumplimiento.consumo;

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

/** El borde con Kafka: correcto, limite e invalido del pacto con nucleo-financiero. */
class ConsumidorDeOperacionesKafkaTest {

    private static final UUID EVENTO = UUID.randomUUID();
    private static final UUID CORRELACION = UUID.randomUUID();

    private static ConsumerRecord<String, String> registro(String cuerpo) {
        var r = new ConsumerRecord<String, String>(
                "aportaya.nucleo_financiero.transaccion_aplicada", 0, 0, "k", cuerpo);
        r.headers().add("event_id", EVENTO.toString().getBytes(StandardCharsets.UTF_8));
        r.headers().add("correlation_id", CORRELACION.toString().getBytes(StandardCharsets.UTF_8));
        return r;
    }

    @Test
    @DisplayName(
            "pacto con nucleo-financiero · consumidor: lee el ejemplo, y el evento no lleva nada mas que el identificador")
    void pacto() throws IOException {
        String archivo = "contratos/pactos/nucleo-financiero-cumplimiento-transaccion-aplicada.json";
        Path raiz = Path.of("").toAbsolutePath();
        while (raiz != null && !Files.isRegularFile(raiz.resolve(archivo))) {
            raiz = raiz.getParent();
        }
        JsonNode pacto = new ObjectMapper().readTree(Files.readString(raiz.resolve(archivo)));

        var aviso =
                ConsumidorDeOperacionesKafka.leer(registro(pacto.path("ejemplo").toString()));
        assertThat(aviso.transaccionId().toString())
                .isEqualTo(pacto.path("ejemplo").path("transaccionId").asText());
        assertThat(aviso.eventoId()).isEqualTo(EVENTO);
        assertThat(aviso.correlationId()).isEqualTo(CORRELACION);
        assertThat(pacto.path("campos").fieldNames()).toIterable().containsExactly("transaccionId");
    }

    @Test
    @DisplayName("limite: un campo de mas no molesta")
    void campoDeMas() {
        UUID id = UUID.randomUUID();
        assertThat(ConsumidorDeOperacionesKafka.leer(registro("{\"transaccionId\":\"" + id + "\",\"otro\":1}"))
                        .transaccionId())
                .isEqualTo(id);
    }

    @Test
    @DisplayName(
            "invalido: sin identificador, con uno que no es UUID, vacio, que no es JSON o sin cabeceras se rechaza")
    void malFormado() {
        for (String cuerpo : new String[] {"{}", "{\"transaccionId\":\"x\"}", "{\"transaccionId\":7}", "", "no-json"}) {
            assertThatThrownBy(() -> ConsumidorDeOperacionesKafka.leer(registro(cuerpo)))
                    .isInstanceOf(IllegalArgumentException.class);
        }
        var sinCabeceras =
                new ConsumerRecord<String, String>("t", 0, 0, "k", "{\"transaccionId\":\"" + UUID.randomUUID() + "\"}");
        assertThatThrownBy(() -> ConsumidorDeOperacionesKafka.leer(sinCabeceras))
                .hasMessageContaining("event_id");
    }
}
