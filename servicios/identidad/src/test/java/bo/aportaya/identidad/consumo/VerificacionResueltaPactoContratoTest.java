package bo.aportaya.identidad.consumo;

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
 * H4.S3.M4 · la mitad CONSUMIDORA del pacto {@code contratos/pactos/kyc-identidad-verificacion-resuelta.json}: el
 * {@code ejemplo} del MISMO archivo que verifica la mitad productora (la prueba homonima de kyc) se lee como lo lee el
 * consumidor de Kafka, con las cabeceras del outbox. Lo que el pacto exige se lee; lo que viola el pacto se rechaza.
 */
class VerificacionResueltaPactoContratoTest {

    private static final ObjectMapper JSON = new ObjectMapper();

    private static JsonNode pacto() throws IOException {
        String archivo = "contratos/pactos/kyc-identidad-verificacion-resuelta.json";
        Path p = Path.of("").toAbsolutePath();
        while (p != null && !Files.isRegularFile(p.resolve(archivo))) {
            p = p.getParent();
        }
        assertThat(p).as("el pacto existe").isNotNull();
        return JSON.readTree(Files.readString(p.resolve(archivo), StandardCharsets.UTF_8));
    }

    private static ConsumerRecord<String, String> registro(JsonNode cuerpo, UUID eventId, UUID correlationId)
            throws IOException {
        var r = new ConsumerRecord<>(
                pacto().get("topico").asText(),
                0,
                0L,
                cuerpo.get("verificacionId").asText(),
                cuerpo.toString());
        r.headers().add("event_id", eventId.toString().getBytes(StandardCharsets.UTF_8));
        r.headers().add("correlation_id", correlationId.toString().getBytes(StandardCharsets.UTF_8));
        return r;
    }

    private static ConsumerRecord<String, String> conCabeceras(ConsumerRecord<String, String> r) {
        r.headers().add("event_id", UUID.randomUUID().toString().getBytes(StandardCharsets.UTF_8));
        r.headers().add("correlation_id", UUID.randomUUID().toString().getBytes(StandardCharsets.UTF_8));
        return r;
    }

    @Test
    @DisplayName("correcto: el ejemplo del pacto se lee entero, con las cabeceras del outbox")
    void consumidorLeeElEjemploDelPacto() throws IOException {
        JsonNode pacto = pacto();
        JsonNode ejemplo = pacto.get("ejemplo");
        UUID eventId = UUID.randomUUID();
        UUID correlationId = UUID.randomUUID();

        var e = ConsumidorDeVerificacionesResueltasKafka.leer(registro(ejemplo, eventId, correlationId));

        assertThat(pacto.get("topico").asText())
                .isEqualTo("aportaya." + pacto.get("tipo").asText());
        assertThat(e.eventoId()).isEqualTo(eventId);
        assertThat(e.correlationId()).isEqualTo(correlationId);
        assertThat(e.verificacionId()).hasToString(ejemplo.get("verificacionId").asText());
        assertThat(e.usuarioId()).hasToString(ejemplo.get("usuarioId").asText());
        assertThat(e.decision()).isEqualTo(ejemplo.get("decision").asText());
        assertThat(e.nivelKyc()).isEqualTo(ejemplo.get("nivelKyc").asText());
        assertThat(e.revisadaPor()).hasToString(ejemplo.get("revisadaPor").asText());
    }

    @Test
    @DisplayName("limite: una RECHAZADA con nivel NINGUNO (los bordes de los enumerados del pacto) se lee")
    void rechazoEnElBordeDelPacto() throws IOException {
        ObjectNode cuerpo = (ObjectNode) pacto().get("ejemplo").deepCopy();
        cuerpo.put("decision", "RECHAZADA");
        cuerpo.put("nivelKyc", "NINGUNO");

        var e = ConsumidorDeVerificacionesResueltasKafka.leer(registro(cuerpo, UUID.randomUUID(), UUID.randomUUID()));

        assertThat(e.decision()).isEqualTo("RECHAZADA");
        assertThat(e.nivelKyc()).isEqualTo("NINGUNO");
    }

    @Test
    @DisplayName("invalido: falta un campo que el consumidor exige, o la decision esta fuera del pacto -> se rechaza")
    void fueraDelPactoSeRechaza() throws IOException {
        JsonNode pacto = pacto();
        for (JsonNode exigido : pacto.get("consumidorExige")) {
            ObjectNode cuerpo = (ObjectNode) pacto.get("ejemplo").deepCopy();
            cuerpo.remove(exigido.asText());
            var sinCampo = conCabeceras(new ConsumerRecord<>("t", 0, 0L, "k", cuerpo.toString()));
            assertThatThrownBy(() -> ConsumidorDeVerificacionesResueltasKafka.leer(sinCampo))
                    .as("sin %s", exigido.asText())
                    .isInstanceOf(IllegalArgumentException.class);
        }
        ObjectNode aprobadaRara = (ObjectNode) pacto.get("ejemplo").deepCopy();
        aprobadaRara.put("decision", "APROBADA_A_MEDIAS");
        assertThatThrownBy(() -> ConsumidorDeVerificacionesResueltasKafka.leer(
                        registro(aprobadaRara, UUID.randomUUID(), UUID.randomUUID())))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("decision fuera del pacto");
        // Sin cabecera event_id no hay deduplicacion posible: se rechaza antes de tocar la base.
        var sinCabecera =
                new ConsumerRecord<>("t", 0, 0L, "k", pacto.get("ejemplo").toString());
        assertThatThrownBy(() -> ConsumidorDeVerificacionesResueltasKafka.leer(sinCabecera))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("event_id");
    }
}
