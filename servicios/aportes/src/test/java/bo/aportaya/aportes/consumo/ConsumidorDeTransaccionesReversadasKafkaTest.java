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

/**
 * P-22 · el borde con Kafka de la reversa de un aporte, sin broker, contra el ejemplo del pacto
 * {@code contratos/pactos/nucleo-financiero-aportes-transaccion-reversada.json}. No cubre el broker real ni el contenedor
 * de listeners.
 */
class ConsumidorDeTransaccionesReversadasKafkaTest {

    private static final String ARCHIVO = "contratos/pactos/nucleo-financiero-aportes-transaccion-reversada.json";

    private static JsonNode pacto() throws IOException {
        Path p = Path.of("").toAbsolutePath();
        while (p != null && !Files.isRegularFile(p.resolve(ARCHIVO))) {
            p = p.getParent();
        }
        assertThat(p).as("el pacto existe").isNotNull();
        return new ObjectMapper().readTree(Files.readString(p.resolve(ARCHIVO), StandardCharsets.UTF_8));
    }

    private static ConsumerRecord<String, String> registro(String cuerpo, String... cabeceras) {
        var r = new ConsumerRecord<>("aportaya.nucleo_financiero.transaccion_reversada", 0, 0L, "clave", cuerpo);
        for (int i = 0; i < cabeceras.length; i += 2) {
            r.headers().add(cabeceras[i], cabeceras[i + 1].getBytes(StandardCharsets.UTF_8));
        }
        return r;
    }

    private static ConsumerRecord<String, String> conCabeceras(String cuerpo) {
        return registro(
                cuerpo,
                "event_id",
                UUID.randomUUID().toString(),
                "correlation_id",
                UUID.randomUUID().toString());
    }

    @Test
    @DisplayName("pacto · correcto: el consumidor entiende el ejemplo del reverso (original, origen, importe y moneda)")
    void correcto() throws IOException {
        JsonNode pacto = pacto();
        JsonNode ejemplo = pacto.path("ejemplo");
        UUID evento = UUID.randomUUID();

        var r = ConsumidorDeTransaccionesReversadasKafka.leer(registro(
                ejemplo.toString(),
                "event_id",
                evento.toString(),
                "correlation_id",
                UUID.randomUUID().toString()));

        assertThat(r.eventoId()).isEqualTo(evento);
        assertThat(r.transaccionOriginalId().toString())
                .isEqualTo(ejemplo.path("transaccionOriginalId").asText());
        assertThat(r.origenTipo()).isEqualTo("OBLIGACION_APORTE");
        assertThat(r.origenId().toString()).isEqualTo(ejemplo.path("origenId").asText());
        assertThat(r.monto().toString()).contains("25.00");
        assertThat(r.monto().moneda().name()).isEqualTo("BOB");
        for (JsonNode campo : pacto.path("consumidorExige")) {
            assertThat(ejemplo.has(campo.asText())).as(campo.asText()).isTrue();
        }
        assertThat(pacto.path("topico").asText()).isEqualTo("aportaya.nucleo_financiero.transaccion_reversada");
    }

    @Test
    @DisplayName("pacto · limite: sin el contra-asiento opcional y con otro origen (no es un aporte) se lee igual")
    void limite() throws IOException {
        ObjectNode sinOpcional = ((ObjectNode) pacto().path("ejemplo").deepCopy());
        sinOpcional.remove("asientoContraId");
        sinOpcional.put("origenTipo", "RECARGA");

        var r = ConsumidorDeTransaccionesReversadasKafka.leer(conCabeceras(sinOpcional.toString()));

        assertThat(r.origenTipo()).isEqualTo("RECARGA");
    }

    @Test
    @DisplayName(
            "pacto · invalido: sin cabecera o sin campo, id no UUID, importe no decimal o con tres decimales, moneda"
                    + " desconocida o cuerpo que no es JSON se RECHAZAN (excepcion): nunca se ignoran")
    void invalido() throws IOException {
        String ejemplo = pacto().path("ejemplo").toString();
        String id = UUID.randomUUID().toString();
        assertThatThrownBy(() -> ConsumidorDeTransaccionesReversadasKafka.leer(registro(ejemplo, "event_id", id)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ConsumidorDeTransaccionesReversadasKafka.leer(
                        registro(ejemplo, "event_id", "no-es-uuid", "correlation_id", id)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ConsumidorDeTransaccionesReversadasKafka.leer(conCabeceras("esto no es json")))
                .isInstanceOf(IllegalArgumentException.class);
        for (String sinCampo : new String[] {"transaccionOriginalId", "origenTipo", "origenId", "monto", "moneda"}) {
            var recortado = ((ObjectNode) pacto().path("ejemplo").deepCopy()).without(sinCampo);
            assertThatThrownBy(() -> ConsumidorDeTransaccionesReversadasKafka.leer(conCabeceras(recortado.toString())))
                    .as("sin " + sinCampo)
                    .isInstanceOf(IllegalArgumentException.class);
        }
        String[][] malos = {{"monto", "diez"}, {"monto", "25.001"}, {"moneda", "XXX"}, {"origenId", "no-es-uuid"}};
        for (String[] malo : malos) {
            var roto = ((ObjectNode) pacto().path("ejemplo").deepCopy()).put(malo[0], malo[1]);
            assertThatThrownBy(() -> ConsumidorDeTransaccionesReversadasKafka.leer(conCabeceras(roto.toString())))
                    .as(malo[0] + "=" + malo[1])
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }
}
