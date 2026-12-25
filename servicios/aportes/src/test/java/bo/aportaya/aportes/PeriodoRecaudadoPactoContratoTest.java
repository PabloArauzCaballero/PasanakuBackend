package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import org.jooq.Record;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * EJEC-20 · la mitad PRODUCTORA del pacto {@code contratos/pactos/aportes-entregas-periodo-recaudado.json}: el evento que
 * deja en el outbox el pago real que completa el periodo se compara contra el MISMO archivo que lee la mitad consumidora
 * ({@code PactosDeLaEntregaAutomaticaTest} de entregas). Cubre la fila del outbox; la conversion fila→mensaje Kafka es
 * {@code EnvelopeDeEvento} de comun-mensajeria ({@code event_id}=id, {@code correlation_id}, clave=agregado_id).
 */
class PeriodoRecaudadoPactoContratoTest extends BaseDePeriodoRecaudado {

    private static final ObjectMapper JSON = new ObjectMapper();

    private static JsonNode pacto() throws IOException {
        String archivo = "contratos/pactos/aportes-entregas-periodo-recaudado.json";
        Path p = Path.of("").toAbsolutePath();
        while (p != null && !Files.isRegularFile(p.resolve(archivo))) {
            p = p.getParent();
        }
        assertThat(p).as("el pacto existe").isNotNull();
        return JSON.readTree(Files.readString(p.resolve(archivo), StandardCharsets.UTF_8));
    }

    private static Set<String> claves(JsonNode nodo) {
        Set<String> s = new TreeSet<>();
        nodo.fieldNames().forEachRemaining(s::add);
        return s;
    }

    private Record filaDelAviso(UUID periodo) {
        return dslFixtura.fetchOne(
                """
                SELECT id, tipo, agregado, agregado_id, payload::text AS cuerpo, correlation_id
                  FROM aportes.evento_dominio WHERE tipo = ? AND agregado_id = ?
                """,
                TIPO,
                periodo);
    }

    @Test
    @DisplayName(
            "correcto: el evento producido tiene EXACTAMENTE los campos del pacto, su tipo, su topico y su agregado")
    void productorCumpleElPacto() throws IOException {
        JsonNode pacto = pacto();
        var p = periodoCon(2);
        for (UUID o : p.obligaciones()) {
            pagar(o, p.ctx(), "500.00");
        }

        Record fila = filaDelAviso(p.periodoId());
        JsonNode cuerpo = JSON.readTree(fila.get("cuerpo", String.class));

        assertThat(fila.get("tipo", String.class)).isEqualTo(pacto.get("tipo").asText());
        assertThat("aportaya." + fila.get("tipo", String.class))
                .isEqualTo(pacto.get("topico").asText());
        assertThat(fila.get("agregado", String.class))
                .isEqualTo(pacto.get("agregado").asText());
        // La clave del mensaje es el agregado: el pacto dice que es el periodo.
        assertThat(fila.get("agregado_id", UUID.class)).isEqualTo(p.periodoId());
        assertThat(claves(cuerpo)).isEqualTo(claves(pacto.get("campos")));
        assertThat(claves(cuerpo)).isEqualTo(claves(pacto.get("ejemplo")));
        pacto.get("consumidorExige")
                .forEach(c -> assertThat(cuerpo.hasNonNull(c.asText())).isTrue());

        assertThat(UUID.fromString(cuerpo.get("periodoId").asText())).isEqualTo(p.periodoId());
        assertThat(UUID.fromString(cuerpo.get("grupoId").asText())).isEqualTo(p.grupoId());
        assertThat(cuerpo.get("motivo").asText()).isEqualTo("COMPLETO");
        assertThat(OffsetDateTime.parse(cuerpo.get("ocurridoEn").asText()).getOffset())
                .isEqualTo(ZoneOffset.UTC);
        // Las cabeceras del pacto salen de columnas que el outbox exige.
        assertThat(fila.get("id", UUID.class)).isNotNull();
        assertThat(fila.get("correlation_id", UUID.class)).isNotNull();
    }

    @Test
    @DisplayName("limite: el motivo producido esta dentro del enumerado del pacto")
    void motivoDentroDelPacto() throws IOException {
        Set<String> motivos = new TreeSet<>(Arrays.asList(
                pacto().get("campos").get("motivo").asText().replace(" ", "").split("\\|")));
        var p = periodoCon(1);
        pagar(p.obligaciones().get(0), p.ctx(), "500.00");

        JsonNode cuerpo = JSON.readTree(filaDelAviso(p.periodoId()).get("cuerpo", String.class));

        assertThat(motivos).containsExactly("COMPLETO", "GRACIA_VENCIDA");
        assertThat(motivos).contains(cuerpo.get("motivo").asText());
    }

    @Test
    @DisplayName("invalido: el evento no lleva importes, moneda ni identificadores de personas (el pacto lo prohibe)")
    void sinImportesNiPersonas() throws IOException {
        var p = periodoCon(1);
        pagar(p.obligaciones().get(0), p.ctx(), "500.00");

        String cuerpo = filaDelAviso(p.periodoId()).get("cuerpo", String.class);

        assertThat(claves(JSON.readTree(cuerpo)))
                .doesNotContain("monto", "moneda", "recaudado", "participanteId", "usuarioId", "cupoId");
        assertThat(JSON.readTree(cuerpo).findValuesAsText("monto")).isEmpty();
    }
}
