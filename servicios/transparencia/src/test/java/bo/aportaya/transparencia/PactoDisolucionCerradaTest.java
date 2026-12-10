package bo.aportaya.transparencia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.transparencia.consumo.ConsumidorDeDisolucionCerradaKafka;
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
 * {@code contratos/pactos/garantia-transparencia-disolucion-cerrada.json}: el MISMO archivo que verifica el productor
 * ({@code DisolucionCerradaPactoContratoTest} de garantia). No cubre el broker real ni el contenedor de listeners.
 */
class PactoDisolucionCerradaTest {

    private static final String PACTO = "contratos/pactos/garantia-transparencia-disolucion-cerrada.json";

    private static JsonNode pacto() throws IOException {
        Path p = Path.of("").toAbsolutePath();
        while (p != null && !Files.isRegularFile(p.resolve(PACTO))) {
            p = p.getParent();
        }
        assertThat(p).as("el pacto existe").isNotNull();
        return new ObjectMapper().readTree(Files.readString(p.resolve(PACTO), StandardCharsets.UTF_8));
    }

    private static ConsumerRecord<String, String> registro(JsonNode cuerpo, boolean conCabeceras) {
        var r = new ConsumerRecord<>("aportaya.garantia.disolucion_cerrada", 0, 0L, "clave", cuerpo.toString());
        if (conCabeceras) {
            r.headers().add("event_id", UUID.randomUUID().toString().getBytes(StandardCharsets.UTF_8));
            r.headers().add("correlation_id", UUID.randomUUID().toString().getBytes(StandardCharsets.UTF_8));
        }
        return r;
    }

    @Test
    @DisplayName("correcto · lee el ejemplo del pacto entero: disolucion, grupo y el instante del cierre")
    void leeElEjemploDelPacto() throws IOException {
        JsonNode ejemplo = pacto().get("ejemplo");

        var aviso = ConsumidorDeDisolucionCerradaKafka.leer(registro(ejemplo, true));

        assertThat(aviso.disolucionId())
                .isEqualTo(UUID.fromString(ejemplo.get("disolucionId").asText()));
        assertThat(aviso.grupoId())
                .isEqualTo(UUID.fromString(ejemplo.get("grupoId").asText()));
        assertThat(aviso.cerradaEn())
                .isEqualTo(OffsetDateTime.parse(ejemplo.get("momento").asText()));
    }

    @Test
    @DisplayName("limite · el evento de ANTES de la ampliacion (sin grupoId ni momento) se rechaza, no se ignora")
    void eventoAnteriorALaAmpliacion() throws IOException {
        ObjectNode viejo = pacto().get("ejemplo").deepCopy();
        viejo.remove("grupoId");
        viejo.remove("momento");

        assertThatThrownBy(() -> ConsumidorDeDisolucionCerradaKafka.leer(registro(viejo, true)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("grupoId");
    }

    @Test
    @DisplayName("invalido · sin cabecera, sin un campo exigido o con una fecha que no es ISO se rechaza")
    void rechazaLoIncompleto() throws IOException {
        JsonNode ejemplo = pacto().get("ejemplo");
        assertThatThrownBy(() -> ConsumidorDeDisolucionCerradaKafka.leer(registro(ejemplo, false)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("cabecera");
        for (JsonNode exigido : pacto().get("consumidorExige")) {
            ObjectNode sin = ejemplo.deepCopy();
            sin.remove(exigido.asText());
            assertThatThrownBy(() -> ConsumidorDeDisolucionCerradaKafka.leer(registro(sin, true)))
                    .as("sin " + exigido.asText())
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining(exigido.asText());
        }
        ObjectNode fecha = ejemplo.deepCopy();
        fecha.put("momento", "ayer");
        assertThatThrownBy(() -> ConsumidorDeDisolucionCerradaKafka.leer(registro(fecha, true)))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
