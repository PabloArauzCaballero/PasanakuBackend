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
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** La mitad consumidora de {@code contratos/pactos/publicidad-nucleo-financiero-socio-frenado.json} y {@code …-liberado.json}. */
class FrenoDeSocioPactoContratoTest {

    private static final ObjectMapper JSON = new ObjectMapper();

    private static JsonNode pacto(String cual) throws IOException {
        String archivo = "contratos/pactos/publicidad-nucleo-financiero-socio-" + cual + ".json";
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
        return r;
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource({"frenado,true", "liberado,false"})
    @DisplayName("correcto: el ejemplo del pacto se lee tal cual, y un campo de mas no lo rompe")
    void ejemplo(String cual, boolean frenado) throws IOException {
        var pacto = pacto(cual);
        ObjectNode cuerpo = pacto.get("ejemplo").deepCopy();
        cuerpo.put("otro", "x");

        var aviso = ConsumidorDeFrenosDeSociosKafka.leer(registro(pacto, cuerpo), frenado);

        assertThat(aviso.socioId()).hasToString(cuerpo.get("socioId").asText());
        assertThat(aviso.freno().version()).isEqualTo(cuerpo.get("version").asLong());
        assertThat(aviso.freno().frenado()).isEqualTo(frenado);
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource({"frenado,true", "liberado,false"})
    @DisplayName("invalido: sin negocio, sin version o con una que no es un numero posible, se rechaza y se reintenta")
    void invalido(String cual, boolean frenado) throws IOException {
        var pacto = pacto(cual);
        for (JsonNode exigido : pacto.get("consumidorExige")) {
            ObjectNode sin = pacto.get("ejemplo").deepCopy();
            sin.remove(exigido.asText());
            assertThatThrownBy(() -> ConsumidorDeFrenosDeSociosKafka.leer(registro(pacto, sin), frenado))
                    .isInstanceOf(IllegalArgumentException.class);
        }
        for (String version : new String[] {"-1", "uno"}) {
            ObjectNode rara = pacto.get("ejemplo").deepCopy();
            rara.put("version", version);
            assertThatThrownBy(() -> ConsumidorDeFrenosDeSociosKafka.leer(registro(pacto, rara), frenado))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }
}
