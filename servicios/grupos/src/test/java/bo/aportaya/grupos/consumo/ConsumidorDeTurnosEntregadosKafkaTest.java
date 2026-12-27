package bo.aportaya.grupos.consumo;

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

/** La mitad CONSUMIDORA del pacto {@code contratos/pactos/entregas-grupos-turno-entregado.json}, sobre su ejemplo, y la del aviso que lo deshace. */
class ConsumidorDeTurnosEntregadosKafkaTest {

    private static final String PACTO = "contratos/pactos/entregas-grupos-turno-entregado.json";
    private static final String DEVUELTO = "contratos/pactos/entregas-grupos-turno-devuelto.json";

    private static JsonNode pacto() throws IOException {
        return pacto(PACTO);
    }

    private static JsonNode pacto(String cual) throws IOException {
        Path p = Path.of("").toAbsolutePath();
        while (p != null && !Files.isRegularFile(p.resolve(cual))) {
            p = p.getParent();
        }
        assertThat(p).as("el pacto existe").isNotNull();
        return new ObjectMapper().readTree(Files.readString(p.resolve(cual), StandardCharsets.UTF_8));
    }

    private static ConsumerRecord<String, String> registro(String cuerpo, boolean conCabeceras) {
        var r = new ConsumerRecord<>("aportaya.entregas.turno_entregado", 0, 0L, "clave", cuerpo);
        if (conCabeceras) {
            r.headers().add("event_id", UUID.randomUUID().toString().getBytes(StandardCharsets.UTF_8));
            r.headers().add("correlation_id", UUID.randomUUID().toString().getBytes(StandardCharsets.UTF_8));
        }
        return r;
    }

    @Test
    @DisplayName("correcto · lee el ejemplo del pacto: grupo, período y turno")
    void leeElEjemplo() throws IOException {
        JsonNode ejemplo = pacto().get("ejemplo");

        var aviso = ConsumidorDeTurnosEntregadosKafka.leer(registro(ejemplo.toString(), true));

        assertThat(aviso.grupoId()).hasToString(ejemplo.get("grupoId").asText());
        assertThat(aviso.periodoId()).hasToString(ejemplo.get("periodoId").asText());
        assertThat(aviso.turnoId()).hasToString(ejemplo.get("turnoId").asText());
    }

    @Test
    @DisplayName("invalido · sin un campo exigido, sin cabeceras, vacío o ilegible se rechaza, no se ignora")
    void loIncompletoSeRechaza() throws IOException {
        JsonNode pacto = pacto();
        for (JsonNode exigido : pacto.get("consumidorExige")) {
            ObjectNode sin = pacto.get("ejemplo").deepCopy();
            sin.remove(exigido.asText());
            assertThatThrownBy(() -> ConsumidorDeTurnosEntregadosKafka.leer(registro(sin.toString(), true)))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining(exigido.asText());
        }
        String entero = pacto.get("ejemplo").toString();
        assertThatThrownBy(() -> ConsumidorDeTurnosEntregadosKafka.leer(registro(entero, false)))
                .isInstanceOf(IllegalArgumentException.class);
        for (String ilegible : new String[] {null, "", "[]", "{"}) {
            assertThatThrownBy(() -> ConsumidorDeTurnosEntregadosKafka.leer(registro(ilegible, true)))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Test
    @DisplayName("devuelto · lee el ejemplo del pacto y rechaza cada campo exigido que falte")
    void elDevuelto() throws IOException {
        JsonNode pacto = pacto(DEVUELTO);
        JsonNode ejemplo = pacto.get("ejemplo");

        var aviso = ConsumidorDeTurnosDevueltosKafka.leer(registro(ejemplo.toString(), true));

        assertThat(aviso.turnoId()).hasToString(ejemplo.get("turnoId").asText());
        assertThat(aviso.ordenId()).hasToString(ejemplo.get("ordenId").asText());
        assertThat(aviso.devueltoEn())
                .isEqualTo(
                        java.time.OffsetDateTime.parse(ejemplo.get("devueltoEn").asText()));
        for (JsonNode exigido : pacto.get("consumidorExige")) {
            ObjectNode sin = ejemplo.deepCopy();
            sin.remove(exigido.asText());
            assertThatThrownBy(() -> ConsumidorDeTurnosDevueltosKafka.leer(registro(sin.toString(), true)))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining(exigido.asText());
        }
        ObjectNode sinFecha = ejemplo.deepCopy();
        sinFecha.put("devueltoEn", "ayer");
        assertThatThrownBy(() -> ConsumidorDeTurnosDevueltosKafka.leer(registro(sinFecha.toString(), true)))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
