package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.aportes.infraestructura.PagoEnProcesoRepositorio;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** La mitad PRODUCTORA de los cuatro pactos de CU-173: el evento real del outbox contra el archivo que lee quien lo consume. */
class PagoSinAplicarPactoContratoTest extends BaseDePagosSinAplicar {

    private static final ObjectMapper JSON = new ObjectMapper();

    @Test
    @DisplayName(
            "correcto: los cuatro eventos tienen exactamente los campos de su pacto, y el asiento es el del ejemplo")
    void cumplenElPacto() throws IOException {
        var c = cuota("500.00");
        qr(c, "ref-p", "500.00");
        var pago = pagarConSaldo(c, "500.00");
        aviso("e-p", "ref-p", "500.00", T0);
        resolver(pago, PagoEnProcesoRepositorio.RECHAZADO);
        assertThat(aplicarEnEspera()).isEqualTo(1);

        for (String nombre : new String[] {
            "aportes-notificaciones-pago-sin-aplicar",
            "aportes-notificaciones-pago-sin-aplicar-resuelto",
            "aportes-nucleo-financiero-pago-por-aplicar-registrado",
            "aportes-nucleo-financiero-pago-por-aplicar-reversada"
        }) {
            JsonNode pacto = pacto(nombre);
            var fila = dslFixtura.fetchSingle(
                    "SELECT agregado, payload::text AS cuerpo FROM aportes.evento_dominio WHERE tipo = ?",
                    pacto.get("tipo").asText());
            JsonNode cuerpo = JSON.readTree(fila.get("cuerpo", String.class));
            assertThat(fila.get("agregado", String.class))
                    .as(nombre)
                    .isEqualTo(pacto.get("agregado").asText());
            assertThat(claves(cuerpo))
                    .as(nombre)
                    .isEqualTo(claves(pacto.get("campos")))
                    .isEqualTo(claves(pacto.get("ejemplo")));
            if (cuerpo.has("asiento")) {
                assertThat(cuerpo.at("/asiento/origenId").asText())
                        .isEqualTo(cuerpo.get("pagoSinAplicarId").asText());
                assertThat(cuerpo.at("/asiento/partidas")).as(nombre).isEqualTo(pacto.at("/ejemplo/asiento/partidas"));
            }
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
