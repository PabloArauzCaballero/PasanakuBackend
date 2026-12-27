package bo.aportaya.nucleofinanciero.consumo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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

/** El aviso de {@code grupos.reparto_del_cierre} se lee con el ejemplo del pacto. */
class ConsumidorDeRepartoKafkaTest {

    private static final ObjectMapper JSON = new ObjectMapper();

    private static ObjectNode ejemplo() throws IOException {
        Path p = Path.of("").toAbsolutePath();
        while (!Files.isRegularFile(p.resolve("settings.gradle.kts"))) {
            p = p.getParent();
        }
        return (ObjectNode) JSON.readTree(p.resolve("contratos/pactos/grupos-nucleo-financiero-reparto-del-cierre.json")
                        .toFile())
                .get("ejemplo");
    }

    private static ConsumerRecord<String, String> registro(ObjectNode carga) {
        var r = new ConsumerRecord<>("grupos.reparto_del_cierre", 0, 0L, "clave", carga.toString());
        for (String cabecera : new String[] {"event_id", "correlation_id"}) {
            r.headers().add(cabecera, UUID.randomUUID().toString().getBytes(StandardCharsets.UTF_8));
        }
        return r;
    }

    @Test
    @DisplayName("correcto: el ejemplo del pacto trae los turnos y a quien se fue, con lo que debia")
    void correcto() throws IOException {
        var g = ConsumidorDeRepartoKafka.leer(registro(ejemplo()));

        assertThat(g.turnos()).hasSize(2);
        assertThat(g.retirados()).singleElement().satisfies(r -> {
            assertThat(r.maximo().monto()).isEqualByComparingTo("100.00");
            assertThat(r.deuda().orElseThrow().monto()).isEqualByComparingTo("0.00");
        });
    }

    @Test
    @DisplayName("limite: un aviso anterior al campo deuda se lee sin ella, y no como cero")
    void sinDeuda() throws IOException {
        var carga = ejemplo();
        ((ObjectNode) carga.get("retirados").get(0)).remove("deuda");

        assertThat(ConsumidorDeRepartoKafka.leer(registro(carga)).retirados())
                .singleElement()
                .satisfies(r -> assertThat(r.deuda()).isEmpty());
    }

    @Test
    @DisplayName("invalido: sin la lista de retirados o con una deuda que no es un importe se rechaza")
    void invalido() throws IOException {
        var sinLista = ejemplo();
        sinLista.remove("retirados");
        assertThatThrownBy(() -> ConsumidorDeRepartoKafka.leer(registro(sinLista)))
                .isInstanceOf(IllegalArgumentException.class);

        var malaDeuda = ejemplo();
        ((ObjectNode) malaDeuda.get("retirados").get(0)).put("deuda", "mucho");
        assertThatThrownBy(() -> ConsumidorDeRepartoKafka.leer(registro(malaDeuda)))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
