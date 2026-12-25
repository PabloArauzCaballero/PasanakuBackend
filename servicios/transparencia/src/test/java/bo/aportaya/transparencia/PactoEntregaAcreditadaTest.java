package bo.aportaya.transparencia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.transparencia.consumo.ConsumidorDeEntregaAcreditadaKafka;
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

/**
 * tanda2-l3l5 H1.S2.M14 · la mitad consumidora de transparencia del pacto
 * {@code contratos/pactos/entregas-transparencia-entrega-acreditada.json}: el MISMO archivo que verifica el productor
 * ({@code DesembolsoAcreditadoPactoContratoTest} de entregas). No cubre el broker real ni el contenedor de listeners.
 */
class PactoEntregaAcreditadaTest {

    private static final String PACTO = "contratos/pactos/entregas-transparencia-entrega-acreditada.json";

    private static JsonNode pacto() throws IOException {
        Path p = Path.of("").toAbsolutePath();
        while (p != null && !Files.isRegularFile(p.resolve(PACTO))) {
            p = p.getParent();
        }
        assertThat(p).as("el pacto existe").isNotNull();
        return new ObjectMapper().readTree(Files.readString(p.resolve(PACTO), StandardCharsets.UTF_8));
    }

    private static ConsumerRecord<String, String> registro(JsonNode cuerpo, boolean conCabeceras) {
        var r = new ConsumerRecord<>("aportaya.entregas.desembolso_acreditado", 0, 0L, "clave", cuerpo.toString());
        if (conCabeceras) {
            r.headers().add("event_id", UUID.randomUUID().toString().getBytes(StandardCharsets.UTF_8));
            r.headers().add("correlation_id", UUID.randomUUID().toString().getBytes(StandardCharsets.UTF_8));
        }
        return r;
    }

    @Test
    @DisplayName("correcto · lee el ejemplo del pacto entero: entrega, grupo y el instante de la acreditacion")
    void leeElEjemploDelPacto() throws IOException {
        JsonNode ejemplo = pacto().get("ejemplo");

        var aviso = ConsumidorDeEntregaAcreditadaKafka.leer(registro(ejemplo, true));

        assertThat(aviso.entregaId())
                .isEqualTo(UUID.fromString(ejemplo.get("entregaId").asText()));
        assertThat(aviso.grupoId())
                .isEqualTo(UUID.fromString(ejemplo.get("grupoId").asText()));
        assertThat(aviso.acreditadoEn())
                .isEqualTo(OffsetDateTime.parse(ejemplo.get("acreditadoEn").asText()));
    }

    @Test
    @DisplayName("limite · el evento de ANTES de la ampliacion (sin grupoId ni acreditadoEn) se rechaza, no se ignora")
    void eventoAnteriorALaAmpliacion() throws IOException {
        ObjectNode viejo = pacto().get("ejemplo").deepCopy();
        viejo.remove("grupoId");
        viejo.remove("acreditadoEn");

        assertThatThrownBy(() -> ConsumidorDeEntregaAcreditadaKafka.leer(registro(viejo, true)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("grupoId");
    }

    @Test
    @DisplayName("invalido · sin cabecera, sin un campo exigido o con una fecha que no es ISO se rechaza")
    void rechazaLoIncompleto() throws IOException {
        JsonNode ejemplo = pacto().get("ejemplo");
        assertThatThrownBy(() -> ConsumidorDeEntregaAcreditadaKafka.leer(registro(ejemplo, false)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("cabecera");
        for (JsonNode exigido : pacto().get("consumidorExige")) {
            ObjectNode sin = ejemplo.deepCopy();
            sin.remove(exigido.asText());
            assertThatThrownBy(() -> ConsumidorDeEntregaAcreditadaKafka.leer(registro(sin, true)))
                    .as("sin " + exigido.asText())
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining(exigido.asText());
        }
        ObjectNode fecha = ejemplo.deepCopy();
        fecha.put("acreditadoEn", "ayer");
        assertThatThrownBy(() -> ConsumidorDeEntregaAcreditadaKafka.leer(registro(fecha, true)))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
