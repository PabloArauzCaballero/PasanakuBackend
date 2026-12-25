package bo.aportaya.notificaciones.consumo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.notificaciones.aplicacion.AvisosDelExpediente.Novedad;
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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** Cada pacto de {@code garantia} se lee con el codigo del oyente; lo que no se entiende se rechaza. */
class LecturaDeExpedientesTest {

    private static JsonNode pacto(String nombre) throws IOException {
        return new ObjectMapper()
                .readTree(Files.readString(Path.of("")
                        .toAbsolutePath()
                        .resolve("../../contratos/pactos/garantia-notificaciones-" + nombre + ".json")
                        .normalize()));
    }

    private static Novedad leer(JsonNode pacto, JsonNode cuerpo) {
        return MovimientosDeEnsayo.leerExpediente(
                pacto.path("tipo").asText(), UUID.randomUUID(), UUID.randomUUID(), Instant.now(), cuerpo.toString());
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "incumplimiento-declarado",
                "descargo-por-vencer",
                "descargo-resuelto",
                "expediente-firme",
                "apelacion-resuelta"
            })
    @DisplayName("pacto · consumidor: el ejemplo se lee, y sin cualquiera de los campos exigidos se rechaza")
    void pactos(String nombre) throws IOException {
        JsonNode pacto = pacto(nombre);
        var novedad = leer(pacto, pacto.path("ejemplo"));
        assertThat(novedad.usuarioId())
                .hasToString(pacto.path("ejemplo").path("usuarioId").asText());

        for (JsonNode campo : pacto.path("consumidorExige")) {
            ObjectNode sin = pacto.path("ejemplo").deepCopy();
            sin.remove(campo.asText());
            assertThatThrownBy(() -> leer(pacto, sin)).as(campo.asText()).isInstanceOf(IllegalArgumentException.class);
        }
    }

    @ParameterizedTest
    @CsvSource(
            delimiter = '|',
            value = {
                "APORTE_ATRASADO | 500.00 | una cuota de 500.00 BOB que no figura pagada",
                "APORTE_PARCIAL | 120.50 | una cuota pagada en parte, con 120.50 BOB pendientes",
                "PAGO_RECHAZADO_O_REVERSADO | 500.00 | un pago de 500.00 BOB que no se pudo acreditar",
                "FRAUDE_CONFIRMADO | 0.00 | un hecho en tu pasanaku que tenemos que revisar",
                "UN_TIPO_NUEVO | 10.00 | un hecho en tu pasanaku que tenemos que revisar, por 10.00 BOB"
            })
    @DisplayName("el motivo se dice en palabras y sin culpar; lo desconocido, en general")
    void motivos(String tipo, String monto, String dice) throws IOException {
        JsonNode pacto = pacto("incumplimiento-declarado");
        ObjectNode cuerpo = pacto.path("ejemplo").deepCopy();
        cuerpo.put("tipo", tipo).put("monto", monto);

        assertThat(leer(pacto, cuerpo).variables()).containsEntry("asunto", dice);
    }

    @Test
    @DisplayName("rechaza: plazo cero, monto negativo, respuesta que no es si ni no, fecha ilegible")
    void invalidos() throws IOException {
        rechaza("incumplimiento-declarado", "diasHabilesDeDescargo", "0");
        rechaza("incumplimiento-declarado", "monto", "-1.00");
        rechaza("descargo-resuelto", "aceptado", "quizas");
        rechaza("descargo-por-vencer", "fechaLimite", "mañana");
    }

    private static void rechaza(String nombre, String campo, String valor) throws IOException {
        JsonNode pacto = pacto(nombre);
        ObjectNode cuerpo = pacto.path("ejemplo").deepCopy();
        cuerpo.put(campo, valor);
        assertThatThrownBy(() -> leer(pacto, cuerpo)).as(campo).isInstanceOf(IllegalArgumentException.class);
    }
}
