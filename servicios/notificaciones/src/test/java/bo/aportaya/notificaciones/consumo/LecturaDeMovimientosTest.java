package bo.aportaya.notificaciones.consumo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.notificaciones.aplicacion.AvisosDeMovimientos.Movimiento;
import bo.aportaya.notificaciones.dominio.AvisoEnPantallaBloqueada;
import bo.aportaya.notificaciones.dominio.PlantillaRenderizada;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** Cada pacto se lee con el codigo del oyente, y cada aviso que sale de el puede escribir sus plantillas sembradas. */
class LecturaDeMovimientosTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final Path RAIZ =
            Path.of("").toAbsolutePath().resolve("../..").normalize();
    private static final Path DOBLE_DE_COMPRAS =
            Path.of("src/test/resources/pactos-en-camino/publicidad-notificaciones-compra-actualizada.json");

    private static final Path DOBLE_DE_VENTA_EN_LOCAL =
            Path.of("src/test/resources/pactos-en-camino/publicidad-notificaciones-venta-en-local.json");

    private static JsonNode json(Path ruta) throws IOException {
        return JSON.readTree(Files.readString(ruta));
    }

    private static JsonNode pacto(String nombre) throws IOException {
        return json(RAIZ.resolve("contratos/pactos/" + nombre + ".json"));
    }

    private static Movimiento leer(String tema, JsonNode cuerpo) {
        return MovimientosDeEnsayo.leer(
                tema.replaceFirst("^aportaya\\.", ""),
                UUID.randomUUID(),
                UUID.randomUUID(),
                Instant.now(),
                cuerpo.toString());
    }

    /** El cuerpo vigente (la version mas alta) de cada plantilla sembrada. */
    private static Map<String, String> plantillas() throws IOException {
        Map<String, String> cuerpos = new HashMap<>();
        Map<String, Integer> versiones = new HashMap<>();
        for (JsonNode bloque : json(RAIZ.resolve("infra/seeders/minimos/15-eventos-y-plantillas.json"))
                .path("bloques")) {
            if ("version_plantilla".equals(bloque.path("tabla").asText())) {
                for (JsonNode fila : bloque.path("filas")) {
                    String codigo = fila.path("plantilla_id").path("codigo").asText();
                    if (fila.path("version").asInt() > versiones.getOrDefault(codigo, 0)) {
                        versiones.put(codigo, fila.path("version").asInt());
                        cuerpos.put(codigo, fila.path("cuerpo").asText());
                    }
                }
            }
        }
        return cuerpos;
    }

    private static void sePuedenEscribir(Movimiento m) throws IOException {
        var plantillas = plantillas();
        for (var aviso : m.avisos()) {
            assertThat(AvisoEnPantallaBloqueada.de(aviso.tipo()))
                    .as(aviso.tipo())
                    .isPresent();
            for (String canal : new String[] {"IN_APP", "PUSH", "CORREO"}) {
                String codigo = aviso.tipo() + "_" + canal;
                assertThat(plantillas).as("plantilla sembrada").containsKey(codigo);
                assertThat(PlantillaRenderizada.render(plantillas.get(codigo), aviso.variables()))
                        .as(codigo)
                        .doesNotContain("{{");
            }
        }
    }

    @ParameterizedTest
    @CsvSource({
        "nucleo-financiero-notificaciones-recarga-acreditada, usuarioId",
        "nucleo-financiero-notificaciones-transferencia-ejecutada, destinoUsuarioId",
        "nucleo-financiero-notificaciones-retiro-solicitado, usuarioId",
        "nucleo-financiero-notificaciones-retiro-pagado, usuarioId",
        "nucleo-financiero-notificaciones-retiro-rechazado, usuarioId",
        "entregas-notificaciones-cuenta-destino-registrada, usuarioId"
    })
    @DisplayName("pacto · consumidor: el ejemplo avisa a su titular con plantillas que se pueden escribir")
    void pactoDeDinero(String nombre, String titular) throws IOException {
        JsonNode pacto = pacto(nombre);

        var movimiento = leer(pacto.path("topico").asText(), pacto.path("ejemplo"));

        assertThat(movimiento.avisos()).singleElement().satisfies(a -> assertThat(a.usuarioId())
                .hasToString(pacto.path("ejemplo").path(titular).asText()));
        sePuedenEscribir(movimiento);
    }

    @Test
    @DisplayName("pacto de compras (doble declarado): todos sus hechos avisan a alguien con plantillas que existen")
    void pactoDeCompras() throws IOException {
        JsonNode pacto = json(DOBLE_DE_COMPRAS);
        for (JsonNode hecho : pacto.path("hechos")) {
            ObjectNode cuerpo = pacto.path("ejemplo").deepCopy();
            cuerpo.set("hecho", hecho);
            var movimiento = leer(pacto.path("topico").asText(), cuerpo);
            assertThat(movimiento.avisos()).as(hecho.asText()).isNotEmpty();
            sePuedenEscribir(movimiento);
        }
    }

    @Test
    @DisplayName("pacto del pago en el local (doble declarado): avisa a cada uno del negocio, sin importe")
    void pactoDeVentaEnLocal() throws IOException {
        JsonNode pacto = json(DOBLE_DE_VENTA_EN_LOCAL);

        var movimiento = leer(pacto.path("topico").asText(), pacto.path("ejemplo"));

        assertThat(movimiento.avisos()).hasSize(2).allSatisfy(a -> assertThat(a.variables())
                .containsOnlyKeys("comprobante", "fecha"));
        sePuedenEscribir(movimiento);
    }

    @Test
    @DisplayName("limite: un evento anterior al pacto, o la billetera de un socio, no avisa a nadie")
    void sinTitular() throws IOException {
        JsonNode pacto = pacto("nucleo-financiero-notificaciones-transferencia-ejecutada");
        ObjectNode vacio = pacto.path("ejemplo").deepCopy();
        vacio.put("destinoUsuarioId", "");
        ObjectNode viejo = pacto.path("ejemplo").deepCopy();
        viejo.remove("destinoUsuarioId");
        viejo.remove("moneda");

        assertThat(leer(pacto.path("topico").asText(), vacio).avisos()).isEmpty();
        assertThat(leer(pacto.path("topico").asText(), viejo).avisos()).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"0.00", "-5.00", "1.234", "mucho", ""})
    @DisplayName("rechaza: un importe que no es un monto valido va a la cola de fallos")
    void importeInvalido(String monto) throws IOException {
        JsonNode pacto = pacto("nucleo-financiero-notificaciones-retiro-solicitado");
        ObjectNode cuerpo = pacto.path("ejemplo").deepCopy();
        cuerpo.put("monto", monto);

        assertThatThrownBy(() -> leer(pacto.path("topico").asText(), cuerpo))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
