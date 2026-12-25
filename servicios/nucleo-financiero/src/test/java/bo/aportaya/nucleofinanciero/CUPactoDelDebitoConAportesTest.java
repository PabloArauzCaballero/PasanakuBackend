package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.nucleofinanciero.aplicacion.ConsumoDeAportes.Resultado;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** La mitad productora de {@code contratos/pactos/nucleo-financiero-aportes-aporte-aplicado.json}. */
class CUPactoDelDebitoConAportesTest extends BaseDeAportes {

    private static final ObjectMapper JSON = new ObjectMapper();

    private static JsonNode pacto() throws Exception {
        Path raiz = Path.of("").toAbsolutePath();
        while (!Files.exists(raiz.resolve("contratos/pactos"))) {
            raiz = raiz.getParent();
        }
        return JSON.readTree(
                Files.readString(raiz.resolve("contratos/pactos/nucleo-financiero-aportes-aporte-aplicado.json")));
    }

    private JsonNode emitido(String tipo, UUID obligacion) throws Exception {
        return JSON.readTree(dsl.fetchOne(
                        "SELECT payload::text FROM nucleo_financiero.evento_dominio WHERE tipo = ? AND agregado_id = ?",
                        tipo,
                        obligacion)
                .get(0, String.class));
    }

    private static List<String> campos(JsonNode n) {
        var nombres = new ArrayList<String>();
        n.fieldNames().forEachRemaining(nombres::add);
        return nombres;
    }

    @Test
    @DisplayName("pacto con aportes · el débito hecho trae los campos del ejemplo, con el pago y la obligación pedidos")
    void elSi() throws Exception {
        var a = aporte("500.00");
        var e = cobrado(a, "500.00");

        assertThat(procesar(e).resultado()).isEqualTo(Resultado.APLICADO);

        var pacto = pacto();
        var evento = emitido(pacto.path("tipo").asText(), a.obligacion());
        assertThat(campos(evento)).containsExactlyInAnyOrderElementsOf(campos(pacto.path("ejemplo")));
        assertThat(evento.path("pagoId").asText()).isEqualTo(e.pagoId().toString());
        assertThat(evento.path("obligacionId").asText())
                .isEqualTo(a.obligacion().toString());
    }
}
