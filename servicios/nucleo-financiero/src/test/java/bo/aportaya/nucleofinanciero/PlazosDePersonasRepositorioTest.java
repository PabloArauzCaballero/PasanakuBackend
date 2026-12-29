package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.nucleofinanciero.aplicacion.AplicarSalidasDePersona;
import bo.aportaya.nucleofinanciero.aplicacion.AplicarSalidasDePersona.SalidasActualizadas;
import bo.aportaya.nucleofinanciero.dominio.OrigenDeSalidas;
import bo.aportaya.nucleofinanciero.trabajos.RepeticionDePlazos;
import com.fasterxml.jackson.databind.JsonNode;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** Condicion 142 · el aviso neutro de que a una persona no le corre el plazo. Base real y rol real. */
class PlazosDePersonasRepositorioTest extends BaseConRolReal {

    private static final OffsetDateTime HOY = OffsetDateTime.now().truncatedTo(ChronoUnit.MICROS);

    @Autowired
    AplicarSalidasDePersona salidas;

    @Autowired
    RepeticionDePlazos repeticion;

    private UUID aplicar(boolean habilitadas, OffsetDateTime cuando) {
        UUID evento = UUID.randomUUID();
        salidas.aplicar(new SalidasActualizadas(
                evento, UUID.randomUUID(), OrigenDeSalidas.CUMPLIMIENTO, persona, habilitadas, cuando));
        return evento;
    }

    private List<JsonNode> avisos() {
        return dslFixtura
                .fetch(
                        """
                        SELECT payload::text FROM nucleo_financiero.evento_dominio
                         WHERE tipo = 'nucleo_financiero.plazo_de_persona' AND agregado_id = ? ORDER BY ocurrido_en, id
                        """,
                        persona)
                .map(f -> json(f.get(0, String.class)));
    }

    private static JsonNode json(String texto) {
        try {
            return JSON.readTree(texto);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static OffsetDateTime decidido(JsonNode aviso) {
        return OffsetDateTime.parse(aviso.get("decididoEn").asText());
    }

    @Test
    @DisplayName("se detiene y se reanuda con la hora de la decision; repetido o anterior no avisa otra vez")
    void unaVezPorCambio() {
        aplicar(false, HOY.minusHours(2));
        salidas.aplicar(new SalidasActualizadas(
                UUID.randomUUID(), UUID.randomUUID(), OrigenDeSalidas.CUMPLIMIENTO, persona, true, HOY.minusHours(3)));
        assertThat(avisos()).singleElement().satisfies(a -> {
            assertThat(a.get("detenido").asBoolean()).isTrue();
            assertThat(decidido(a).toInstant()).isEqualTo(HOY.minusHours(2).toInstant());
        });
        aplicar(true, HOY.minusHours(1));
        assertThat(avisos()).hasSize(2);
        assertThat(avisos().stream().map(a -> a.get("detenido").asBoolean())).containsExactlyInAnyOrder(true, false);
    }

    private void aplicar(OrigenDeSalidas origen, boolean habilitadas, OffsetDateTime cuando) {
        salidas.aplicar(
                new SalidasActualizadas(UUID.randomUUID(), UUID.randomUUID(), origen, persona, habilitadas, cuando));
    }

    @Test
    @DisplayName("con dos origenes avisa solo si cambia el total, y la hora crece aunque un reloj este atrasado")
    void dosOrigenes() {
        aplicar(OrigenDeSalidas.CUMPLIMIENTO, false, HOY.minusHours(2));
        aplicar(OrigenDeSalidas.IDENTIDAD, false, HOY.minusHours(5));
        aplicar(OrigenDeSalidas.CUMPLIMIENTO, true, HOY.minusHours(1));
        assertThat(avisos()).as("sigue detenido por el otro").hasSize(1);
        // Identidad la suelta con una hora anterior a la del ultimo aviso: igual tiene que ganar en quien cuenta
        // plazos.
        aplicar(OrigenDeSalidas.IDENTIDAD, true, HOY.minusHours(4));
        assertThat(avisos()).hasSize(2);
        var reanudado = avisos().stream()
                .filter(a -> !a.get("detenido").asBoolean())
                .findFirst()
                .orElseThrow();
        assertThat(decidido(reanudado)).isAfter(HOY.minusHours(2));
        repeticion.correr();
        assertThat(avisos()).hasSize(3);
        assertThat(avisos().stream().filter(a -> decidido(a)
                        .toInstant()
                        .equals(decidido(reanudado).toInstant())))
                .as("lo repite con la misma hora")
                .hasSize(2);
    }

    @Test
    @DisplayName(
            "cada dia repite lo detenido, aunque sea viejo, y lo reanudado hace menos de 30 dias, con la misma hora")
    void repeticionDiaria() {
        aplicar(false, HOY.minusDays(90));
        repeticion.correr();
        assertThat(avisos()).hasSize(2).allSatisfy(a -> {
            assertThat(a.get("detenido").asBoolean()).isTrue();
            assertThat(decidido(a).toInstant()).isEqualTo(HOY.minusDays(90).toInstant());
        });

        aplicar(true, HOY.minusDays(31));
        repeticion.correr();
        assertThat(avisos()).as("reanudado hace mucho: no se repite").hasSize(3);

        aplicar(false, HOY.minusDays(30));
        aplicar(true, HOY.minusDays(29));
        repeticion.correr();
        assertThat(avisos().stream()
                        .filter(a ->
                                decidido(a).toInstant().equals(HOY.minusDays(29).toInstant())))
                .hasSize(2)
                .allSatisfy(a -> assertThat(a.get("detenido").asBoolean()).isFalse());
    }

    @Test
    @DisplayName("pacto: lleva exactamente los campos acordados, y ninguno dice por que")
    void pacto() throws IOException {
        Path raiz = Path.of("").toAbsolutePath();
        while (!Files.isDirectory(raiz.resolve("contratos/pactos"))) {
            raiz = raiz.getParent();
        }
        var pacto = json(Files.readString(raiz.resolve("contratos/pactos/nucleo-financiero-plazo-de-persona.json")));
        aplicar(false, HOY);
        assertThat(avisos()).singleElement().satisfies(a -> assertThat(a.fieldNames())
                .toIterable()
                .containsExactlyInAnyOrderElementsOf(() -> pacto.get("campos").fieldNames()));
    }
}
