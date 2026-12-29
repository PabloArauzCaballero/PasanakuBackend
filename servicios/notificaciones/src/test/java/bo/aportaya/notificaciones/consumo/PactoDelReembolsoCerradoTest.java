package bo.aportaya.notificaciones.consumo;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.notificaciones.aplicacion.AvisosDeMovimientos.Movimiento;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Pacto de {@code aportes}: el reembolso que se cerro solo porque su pago ya se devolvio. */
class PactoDelReembolsoCerradoTest {

    private static JsonNode pacto() throws IOException {
        return new ObjectMapper()
                .readTree(Files.readString(Path.of("")
                        .toAbsolutePath()
                        .resolve("../../contratos/pactos/aportes-notificaciones-reembolso-atendido-por-reversa.json")
                        .normalize()));
    }

    private static Movimiento leer(JsonNode cuerpo) {
        return MovimientosDeEnsayo.leer(
                "aportes.reembolso_atendido_por_reversa",
                UUID.randomUUID(),
                UUID.randomUUID(),
                Instant.now(),
                cuerpo.toString());
    }

    @Test
    @DisplayName("avisa a quien pago, no a quien pidio el reembolso, y sin importe ni identificadores")
    void aQuienPago() throws IOException {
        JsonNode ejemplo = pacto().path("ejemplo");

        assertThat(leer(ejemplo).avisos()).singleElement().satisfies(a -> {
            assertThat(a.tipo()).isEqualTo("REEMBOLSO_ATENDIDO_POR_REVERSA");
            assertThat(a.usuarioId().toString())
                    .isEqualTo(ejemplo.path("usuarioId").asText())
                    .isNotEqualTo(ejemplo.path("solicitadoPor").asText());
            assertThat(a.variables()).containsOnlyKeys("fecha");
        });
    }

    @Test
    @DisplayName("limite: si aportes no sabe de quien es el pago, no se avisa a nadie: no se adivina")
    void sinSaberDeQuien() throws IOException {
        ObjectNode sin = pacto().path("ejemplo").deepCopy();
        sin.remove("usuarioId");

        assertThat(leer(sin).avisos()).isEmpty();
    }
}
