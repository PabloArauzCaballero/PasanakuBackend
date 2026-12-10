package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.garantia.consumo.ConsumidorDeGrupoPerfectoKafka;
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
 * H3.S7.M3 · la mitad consumidora de garantia del pacto
 * {@code contratos/pactos/transparencia-garantia-grupo-perfecto-otorgado.json}: el MISMO archivo que verifica el
 * productor ({@code GrupoPerfectoAlCerrarseElCicloResilienciaTest} de transparencia). No cubre el broker real.
 */
class PactoGrupoPerfectoOtorgadoTest {

    private static final String PACTO = "contratos/pactos/transparencia-garantia-grupo-perfecto-otorgado.json";

    private static JsonNode pacto() throws IOException {
        Path p = Path.of("").toAbsolutePath();
        while (p != null && !Files.isRegularFile(p.resolve(PACTO))) {
            p = p.getParent();
        }
        assertThat(p).as("el pacto existe").isNotNull();
        return new ObjectMapper().readTree(Files.readString(p.resolve(PACTO), StandardCharsets.UTF_8));
    }

    private static ConsumerRecord<String, String> registro(JsonNode cuerpo, boolean conCabeceras) {
        var r = new ConsumerRecord<>(
                "aportaya.transparencia.grupo_perfecto_otorgado", 0, 0L, "clave", cuerpo.toString());
        if (conCabeceras) {
            r.headers().add("event_id", UUID.randomUUID().toString().getBytes(StandardCharsets.UTF_8));
            r.headers().add("correlation_id", UUID.randomUUID().toString().getBytes(StandardCharsets.UTF_8));
        }
        return r;
    }

    @Test
    @DisplayName("correcto · lee el ejemplo del pacto entero: el grupo y el numero de ciclo")
    void leeElEjemploDelPacto() throws IOException {
        JsonNode ejemplo = pacto().get("ejemplo");

        var aviso = ConsumidorDeGrupoPerfectoKafka.leer(registro(ejemplo, true));

        assertThat(aviso.grupoId())
                .isEqualTo(UUID.fromString(ejemplo.get("grupoId").asText()));
        assertThat(aviso.ciclo()).isEqualTo(1);
    }

    @Test
    @DisplayName("limite · un ciclo alto (999999) es valido: solo se exige un entero positivo")
    void cicloAlto() throws IOException {
        ObjectNode alto = pacto().get("ejemplo").deepCopy();
        alto.put("ciclo", "999999");

        assertThat(ConsumidorDeGrupoPerfectoKafka.leer(registro(alto, true)).ciclo())
                .isEqualTo(999999);
    }

    @Test
    @DisplayName(
            "invalido · sin cabecera, sin un campo exigido, ciclo cero/negativo/no numerico o uuid ilegible se rechaza")
    void rechazaLoIncompleto() throws IOException {
        JsonNode ejemplo = pacto().get("ejemplo");
        assertThatThrownBy(() -> ConsumidorDeGrupoPerfectoKafka.leer(registro(ejemplo, false)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("cabecera");
        for (JsonNode exigido : pacto().get("consumidorExige")) {
            ObjectNode sin = ejemplo.deepCopy();
            sin.remove(exigido.asText());
            assertThatThrownBy(() -> ConsumidorDeGrupoPerfectoKafka.leer(registro(sin, true)))
                    .as("sin " + exigido.asText())
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining(exigido.asText());
        }
        for (String malo : new String[] {"0", "-3", "dos"}) {
            ObjectNode c = ejemplo.deepCopy();
            c.put("ciclo", malo);
            assertThatThrownBy(() -> ConsumidorDeGrupoPerfectoKafka.leer(registro(c, true)))
                    .as("ciclo " + malo)
                    .isInstanceOf(IllegalArgumentException.class);
        }
        ObjectNode uuid = ejemplo.deepCopy();
        uuid.put("grupoId", "no-es-uuid");
        assertThatThrownBy(() -> ConsumidorDeGrupoPerfectoKafka.leer(registro(uuid, true)))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
