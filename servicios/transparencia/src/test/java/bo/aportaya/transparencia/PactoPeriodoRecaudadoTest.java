package bo.aportaya.transparencia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.transparencia.consumo.ConsumidorDePeriodoRecaudadoKafka;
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
 * F1.L5.M22 · la mitad consumidora de transparencia del pacto {@code contratos/pactos/aportes-entregas-periodo-recaudado.json}:
 * el MISMO archivo que verifica el productor ({@code PeriodoRecaudadoPactoContratoTest} de aportes). No cubre el broker
 * real ni el contenedor de listeners.
 */
class PactoPeriodoRecaudadoTest {

    private static final String PACTO = "contratos/pactos/aportes-entregas-periodo-recaudado.json";

    private static JsonNode pacto() throws IOException {
        Path p = Path.of("").toAbsolutePath();
        while (p != null && !Files.isRegularFile(p.resolve(PACTO))) {
            p = p.getParent();
        }
        assertThat(p).as("el pacto existe").isNotNull();
        return new ObjectMapper().readTree(Files.readString(p.resolve(PACTO), StandardCharsets.UTF_8));
    }

    private static ConsumerRecord<String, String> registro(JsonNode cuerpo, boolean conCabeceras) {
        var r = new ConsumerRecord<>("aportaya.aportes.periodo_recaudado", 0, 0L, "clave", cuerpo.toString());
        if (conCabeceras) {
            r.headers().add("event_id", UUID.randomUUID().toString().getBytes(StandardCharsets.UTF_8));
            r.headers().add("correlation_id", UUID.randomUUID().toString().getBytes(StandardCharsets.UTF_8));
        }
        return r;
    }

    @Test
    @DisplayName("lee el ejemplo del pacto entero: periodo, grupo, motivo y la hora del aviso")
    void leeElEjemploDelPacto() throws IOException {
        JsonNode ejemplo = pacto().get("ejemplo");

        var aviso = ConsumidorDePeriodoRecaudadoKafka.leer(registro(ejemplo, true));

        assertThat(aviso.periodoId())
                .isEqualTo(UUID.fromString(ejemplo.get("periodoId").asText()));
        assertThat(aviso.grupoId())
                .isEqualTo(UUID.fromString(ejemplo.get("grupoId").asText()));
        assertThat(aviso.motivo()).isEqualTo("COMPLETO");
        assertThat(aviso.ocurridoEn())
                .isEqualTo(OffsetDateTime.parse(ejemplo.get("ocurridoEn").asText()));
    }

    @Test
    @DisplayName("rechaza (no ignora) un sobre al que le falta una cabecera, un campo o con una fecha que no es ISO")
    void rechazaLoIncompleto() throws IOException {
        JsonNode ejemplo = pacto().get("ejemplo");
        assertThatThrownBy(() -> ConsumidorDePeriodoRecaudadoKafka.leer(registro(ejemplo, false)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("cabecera");
        for (String campo : new String[] {"periodoId", "grupoId", "motivo", "ocurridoEn"}) {
            ObjectNode sin = ((ObjectNode) ejemplo.deepCopy());
            sin.remove(campo);
            assertThatThrownBy(() -> ConsumidorDePeriodoRecaudadoKafka.leer(registro(sin, true)))
                    .as("sin " + campo)
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining(campo);
        }
        ObjectNode fecha = ((ObjectNode) ejemplo.deepCopy());
        fecha.put("ocurridoEn", "ayer");
        assertThatThrownBy(() -> ConsumidorDePeriodoRecaudadoKafka.leer(registro(fecha, true)))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
