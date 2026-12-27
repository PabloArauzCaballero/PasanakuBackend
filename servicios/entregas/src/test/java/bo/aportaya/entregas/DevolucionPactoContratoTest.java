package bo.aportaya.entregas;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** La mitad PRODUCTORA de los tres pactos de la devolucion: lo que sale de verdad por el outbox, contra el archivo. */
class DevolucionPactoContratoTest extends EscenarioDeDevolucion {

    private static final ObjectMapper JSON = new ObjectMapper();

    @ParameterizedTest
    @ValueSource(
            strings = {
                "entregas-grupos-turno-devuelto",
                "entregas-nucleo-financiero-entrega-reversada",
                "entregas-notificaciones-desembolso-devuelto"
            })
    @DisplayName(
            "correcto: el evento producido tiene exactamente los campos del pacto, y los que el consumidor exige vienen")
    void cumpleElPacto(String nombre) throws IOException {
        JsonNode pacto = pacto(nombre);
        Caso c = caso(true, true);
        UUID orden = emitida(c);
        pago(orden, "PAGO-PACTO");
        devolucion(orden, "DEV-PACTO", "CUENTA_CERRADA", "6000.00");

        var fila = dslFixtura.fetchSingle(
                "SELECT agregado, payload::text AS cuerpo FROM entregas.evento_dominio WHERE tipo = ?",
                pacto.get("tipo").asText());
        JsonNode cuerpo = JSON.readTree(fila.get("cuerpo", String.class));

        assertThat(fila.get("agregado", String.class))
                .isEqualTo(pacto.get("agregado").asText());
        assertThat(claves(cuerpo)).isEqualTo(claves(pacto.get("campos"))).isEqualTo(claves(pacto.get("ejemplo")));
        pacto.get("consumidorExige")
                .forEach(f ->
                        assertThat(cuerpo.hasNonNull(f.asText())).as(f.asText()).isTrue());
        if (cuerpo.has("asiento")) {
            assertThat(claves(cuerpo.at("/asiento/partidas/0")))
                    .isEqualTo(claves(pacto.at("/ejemplo/asiento/partidas/0")));
            assertThat(cuerpo.at("/asiento/partidas/0/cuenta").asText()).isEqualTo("POZO_GRUPO");
            assertThat(cuerpo.at("/asiento/partidas/0/haber").asText()).isEqualTo("6000.00");
        }
    }

    private static Set<String> claves(JsonNode nodo) {
        Set<String> s = new TreeSet<>();
        nodo.fieldNames().forEachRemaining(s::add);
        return s;
    }

    private static JsonNode pacto(String nombre) throws IOException {
        Path raiz = Path.of("").toAbsolutePath();
        while (!Files.isDirectory(raiz.resolve("contratos/pactos"))) {
            raiz = raiz.getParent();
        }
        return JSON.readTree(Files.readString(raiz.resolve("contratos/pactos/" + nombre + ".json")));
    }
}
