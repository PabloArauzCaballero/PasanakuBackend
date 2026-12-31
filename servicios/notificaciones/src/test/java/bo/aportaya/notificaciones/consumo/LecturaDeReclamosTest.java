package bo.aportaya.notificaciones.consumo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.notificaciones.aplicacion.AvisosDeMovimientos.Movimiento;
import bo.aportaya.notificaciones.dominio.puertos.DeQuienEsElReclamo;
import bo.aportaya.notificaciones.dominio.puertos.DeQuienEsElReclamo.Reclamante;
import bo.aportaya.notificaciones.dominio.puertos.DuenoNoDisponible;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Condicion 75 · los tres hechos de un reclamo, con el pacto del productor y un doble de «de quien es» (regla 65). */
class LecturaDeReclamosTest {

    private static final Path PACTOS =
            Path.of("").toAbsolutePath().resolve("../../contratos/pactos").normalize();
    private static final UUID PERSONA = UUID.fromString("ea000000-0000-4000-8000-000000000401");

    private final List<String> preguntas = new ArrayList<>();
    private final DeQuienEsElReclamo dueno = (agregado, esInstancia, correlacion) -> {
        preguntas.add(agregado + " " + esInstancia);
        return new Reclamante(PERSONA, "REC-2026-0001");
    };

    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource({
        "cumplimiento-notificaciones-reclamo-respondido, RECLAMO_RESUELTO, false",
        "cumplimiento-notificaciones-reclamo-prorrogado, RECLAMO_PRORROGADO, false",
        "cumplimiento-notificaciones-instancia-resuelta, RECLAMO_INSTANCIA_RESUELTA, true"
    })
    @DisplayName("correcto: avisa a la persona que dice el dueño, con textos que se pueden escribir")
    void pactos(String nombre, String tipo, boolean esInstancia) throws IOException {
        var pacto = pacto(nombre);
        UUID agregado = UUID.randomUUID();

        var movimiento = leer(pacto, pacto.path("ejemplo").deepCopy(), agregado);

        assertThat(movimiento.avisos()).singleElement().satisfies(a -> {
            assertThat(a.tipo()).isEqualTo(tipo);
            assertThat(a.usuarioId()).isEqualTo(PERSONA);
            assertThat(a.variables()).containsEntry("codigo", "REC-2026-0001");
        });
        assertThat(preguntas).containsExactly(agregado + " " + esInstancia);
        LecturaDeMovimientosTest.sePuedenEscribir(movimiento);
    }

    @ParameterizedTest
    @CsvSource({
        "cumplimiento-notificaciones-reclamo-respondido, resultado",
        "cumplimiento-notificaciones-reclamo-prorrogado, prorrogaHasta"
    })
    @DisplayName("invalido: un valor fuera del pacto va a la cola de fallos sin preguntar de quien es")
    void fueraDelPacto(String nombre, String campo) throws IOException {
        ObjectNode cuerpo = pacto(nombre).path("ejemplo").deepCopy();
        cuerpo.put(campo, "OTRO");

        assertThatThrownBy(() -> leer(pacto(nombre), cuerpo, UUID.randomUUID()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(preguntas).isEmpty();
    }

    @Test
    @DisplayName("limite: si el dueño no contesta no se inventa a quien avisar: sale el error reintentable")
    void sinDueno() throws IOException {
        var pacto = pacto("cumplimiento-notificaciones-reclamo-respondido");
        var registro = registro(pacto, pacto.path("ejemplo"), UUID.randomUUID());

        assertThatThrownBy(() -> LecturaDeReclamos.leer(registro, (a, i, c) -> {
                    throw new DuenoNoDisponible("cumplimiento", "no contesto");
                }))
                .isInstanceOf(DuenoNoDisponible.class);
    }

    private Movimiento leer(JsonNode pacto, JsonNode cuerpo, UUID agregado) {
        return LecturaDeReclamos.leer(registro(pacto, cuerpo, agregado), dueno);
    }

    private static ConsumerRecord<String, String> registro(JsonNode pacto, JsonNode cuerpo, UUID agregado) {
        var registro =
                new ConsumerRecord<>(pacto.path("topico").asText(), 0, 0L, agregado.toString(), cuerpo.toString());
        for (String[] cabecera : new String[][] {
            {"event_id", UUID.randomUUID().toString()},
            {"correlation_id", UUID.randomUUID().toString()},
            {"occurred_at", "2026-12-30T12:00:00Z"}
        }) {
            registro.headers().add(cabecera[0], cabecera[1].getBytes(StandardCharsets.UTF_8));
        }
        return registro;
    }

    private static JsonNode pacto(String nombre) throws IOException {
        return new ObjectMapper().readTree(Files.readString(PACTOS.resolve(nombre + ".json")));
    }
}
