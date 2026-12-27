package bo.aportaya.aportes.consumo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** La mitad CONSUMIDORA del pacto {@code contratos/pactos/grupos-aportes-participante-retirado.json}. */
class PactoParticipanteRetiradoTest {

    private static final String PACTO = "contratos/pactos/grupos-aportes-participante-retirado.json";
    private static final String PERSONA = "a2000000-0000-4000-8000-0000000000aa";

    private static JsonNode pacto() throws IOException {
        Path p = Path.of("").toAbsolutePath();
        while (p != null && !Files.isRegularFile(p.resolve(PACTO))) {
            p = p.getParent();
        }
        assertThat(p).as("el pacto existe").isNotNull();
        return new ObjectMapper().readTree(Files.readString(p.resolve(PACTO), StandardCharsets.UTF_8));
    }

    private static ConsumerRecord<String, String> registro(String clave, String momento, List<String> cabeceras)
            throws IOException {
        JsonNode pacto = pacto();
        var r = new ConsumerRecord<>(
                pacto.get("topico").asText(), 0, 0L, clave, pacto.get("ejemplo").toString());
        for (String c : cabeceras) {
            String valor = "occurred_at".equals(c) ? momento : UUID.randomUUID().toString();
            r.headers().add(c, valor.getBytes(StandardCharsets.UTF_8));
        }
        return r;
    }

    private static List<String> exigidas() throws IOException {
        var nombres = new java.util.ArrayList<String>();
        pacto().get("cabeceras").forEach(c -> nombres.add(c.asText()));
        return nombres;
    }

    @Test
    @DisplayName("correcto · la persona sale de la clave y el momento del retiro, de la cabecera")
    void lee() throws IOException {
        var retirado =
                ConsumidorDeParticipantesRetiradosKafka.leer(registro(PERSONA, "2026-12-25T03:30:00Z", exigidas()));

        assertThat(retirado.participanteId()).hasToString(PERSONA);
        assertThat(retirado.retiradoEn()).isEqualTo(Instant.parse("2026-12-25T03:30:00Z"));
    }

    @Test
    @DisplayName("invalido · sin la clave, sin una cabecera o con una fecha ilegible se rechaza, no se ignora")
    void loIncompletoSeRechaza() throws IOException {
        for (String falta : exigidas()) {
            var sin = exigidas().stream().filter(c -> !c.equals(falta)).toList();
            var r = registro(PERSONA, "2026-12-25T03:30:00Z", sin);
            assertThatThrownBy(() -> ConsumidorDeParticipantesRetiradosKafka.leer(r))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining(falta);
        }
        for (var r : List.of(
                registro(null, "2026-12-25T03:30:00Z", exigidas()),
                registro("no-es-uuid", "2026-12-25T03:30:00Z", exigidas()),
                registro(PERSONA, "ayer", exigidas()))) {
            assertThatThrownBy(() -> ConsumidorDeParticipantesRetiradosKafka.leer(r))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }
}
