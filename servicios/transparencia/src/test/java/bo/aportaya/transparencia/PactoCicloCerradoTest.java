package bo.aportaya.transparencia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.transparencia.consumo.ConsumidorDeCicloCerradoKafka;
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
 * H3.S7.M3 · la mitad consumidora de transparencia del pacto
 * {@code contratos/pactos/grupos-transparencia-ciclo-cerrado.json}: el MISMO archivo que verifica el productor
 * ({@code CUCierreDelCicloDelGrupoTest} de grupos). No cubre el broker real ni el contenedor de listeners.
 */
class PactoCicloCerradoTest {

    private static final String PACTO = "contratos/pactos/grupos-transparencia-ciclo-cerrado.json";

    private static JsonNode pacto() throws IOException {
        Path p = Path.of("").toAbsolutePath();
        while (p != null && !Files.isRegularFile(p.resolve(PACTO))) {
            p = p.getParent();
        }
        assertThat(p).as("el pacto existe").isNotNull();
        return new ObjectMapper().readTree(Files.readString(p.resolve(PACTO), StandardCharsets.UTF_8));
    }

    private static ConsumerRecord<String, String> registro(JsonNode cuerpo, boolean conCabeceras) {
        var r = new ConsumerRecord<>("aportaya.grupos.ciclo_cerrado", 0, 0L, "clave", cuerpo.toString());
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

        var aviso = ConsumidorDeCicloCerradoKafka.leer(registro(ejemplo, true));

        assertThat(aviso.grupoId())
                .isEqualTo(UUID.fromString(ejemplo.get("grupoId").asText()));
        assertThat(aviso.ciclo())
                .isEqualTo(Integer.parseInt(ejemplo.get("ciclo").asText()));
    }

    @Test
    @DisplayName("limite · el ciclo 1 es el minimo valido; un campo de mas (cerradoEn ausente) no impide leerlo")
    void limiteDelCiclo() throws IOException {
        ObjectNode sinMomento = pacto().get("ejemplo").deepCopy();
        sinMomento.remove("cerradoEn");

        assertThat(ConsumidorDeCicloCerradoKafka.leer(registro(sinMomento, true))
                        .ciclo())
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "invalido · sin cabecera, sin un campo exigido, con ciclo cero, negativo o no numerico, o con uuid ilegible se rechaza")
    void rechazaLoIncompleto() throws IOException {
        JsonNode ejemplo = pacto().get("ejemplo");
        assertThatThrownBy(() -> ConsumidorDeCicloCerradoKafka.leer(registro(ejemplo, false)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("cabecera");
        for (JsonNode exigido : pacto().get("consumidorExige")) {
            ObjectNode sin = ejemplo.deepCopy();
            sin.remove(exigido.asText());
            assertThatThrownBy(() -> ConsumidorDeCicloCerradoKafka.leer(registro(sin, true)))
                    .as("sin " + exigido.asText())
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining(exigido.asText());
        }
        for (String malo : new String[] {"0", "-1", "uno", "1.5"}) {
            ObjectNode c = ejemplo.deepCopy();
            c.put("ciclo", malo);
            assertThatThrownBy(() -> ConsumidorDeCicloCerradoKafka.leer(registro(c, true)))
                    .as("ciclo " + malo)
                    .isInstanceOf(IllegalArgumentException.class);
        }
        ObjectNode uuid = ejemplo.deepCopy();
        uuid.put("grupoId", "no-es-uuid");
        assertThatThrownBy(() -> ConsumidorDeCicloCerradoKafka.leer(registro(uuid, true)))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
