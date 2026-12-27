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

    static void sePuedenEscribir(Movimiento m) throws IOException {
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
        "entregas-notificaciones-cuenta-destino-registrada, usuarioId",
        "entregas-notificaciones-cuenta-destino-revision-pedida, titularId",
        "aportes-notificaciones-aporte-compensado, usuarioId",
        "aportes-notificaciones-aporte-revertido, usuarioId",
        "aportes-notificaciones-recargo-generado, usuarioId",
        "entregas-notificaciones-entrega-en-espera, usuarioId",
        "entregas-notificaciones-desembolso-ordenado, usuarioId",
        "entregas-notificaciones-desembolso-rechazado, usuarioId",
        "nucleo-financiero-notificaciones-recarga-rechazada, usuarioId"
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
    @DisplayName("aporte rechazado: si aportes pide no avisar no se avisa; sin ese campo (evento anterior) se avisa")
    void aporteRechazadoSinAviso() throws IOException {
        JsonNode pacto = pacto("aportes-notificaciones-aporte-compensado");
        String tema = pacto.path("topico").asText();
        ObjectNode cuerpo = pacto.path("ejemplo").deepCopy();

        assertThat(leer(tema, cuerpo).avisos()).hasSize(1);
        assertThat(leer(tema, cuerpo.put("avisar", true)).avisos()).hasSize(1);
        assertThat(leer(tema, cuerpo.put("avisar", false)).avisos()).isEmpty();
    }

    @Test
    @DisplayName("aporte pagado por QR y revertido: tiene sus plantillas, sin hablar del saldo")
    void aporteAnulado() throws IOException {
        JsonNode pacto = pacto("aportes-notificaciones-aporte-revertido");
        ObjectNode cuerpo = pacto.path("ejemplo").deepCopy();
        cuerpo.put("canal", "QR_INTEROPERABLE");

        var movimiento = leer(pacto.path("topico").asText(), cuerpo);

        assertThat(movimiento.avisos()).singleElement().satisfies(a -> assertThat(a.tipo())
                .isEqualTo("APORTE_ANULADO"));
        sePuedenEscribir(movimiento);
    }

    @Test
    @DisplayName("pacto de turnos: cada titular recibe todos los suyos; un turno sin usuario no se adivina")
    void pactoDeTurnos() throws IOException {
        JsonNode pacto = pacto("grupos-notificaciones-turnos-asignados");
        String tema = pacto.path("topico").asText();
        ObjectNode cuerpo = pacto.path("ejemplo").deepCopy();

        var movimiento = leer(tema, cuerpo);
        assertThat(movimiento.avisos())
                .extracting(
                        a -> a.variables().get("turno") + "/" + a.variables().get("total"))
                .containsExactlyInAnyOrder("1 y 3/3", "2/3");
        sePuedenEscribir(movimiento);

        ((ObjectNode) cuerpo.path("turnos").get(1)).remove("titularUsuarioId");
        assertThat(leer(tema, cuerpo).avisos()).hasSize(1);
        ((ObjectNode) cuerpo.path("turnos").get(0)).put("numero", 9);
        assertThatThrownBy(() -> leer(tema, cuerpo)).isInstanceOf(IllegalArgumentException.class);
        cuerpo.remove("turnos");
        assertThatThrownBy(() -> leer(tema, cuerpo)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("pacto de la cuenta de un negocio (doble declarado): avisa a cada uno, sin numero de cuenta")
    void pactoDeCuentaDelNegocio() throws IOException {
        JsonNode pacto = json(Path.of(
                "src/test/resources/pactos-en-camino/publicidad-notificaciones-cuenta-de-negocio-cambiada.json"));

        var movimiento = leer(pacto.path("topico").asText(), pacto.path("ejemplo"));

        assertThat(movimiento.avisos()).hasSize(2).allSatisfy(a -> assertThat(a.variables())
                .containsOnlyKeys("fecha"));
        sePuedenEscribir(movimiento);
    }

    @ParameterizedTest
    @CsvSource({
        "nucleo-financiero-notificaciones-reparto-pagado, 1",
        "grupos-notificaciones-grupo-iniciado, 2",
        "entregas-notificaciones-desembolso-acreditado, 1",
        "aportes-notificaciones-pago-automatico-apagado, 1",
        "aportes-notificaciones-pago-sin-aplicar, 1",
        "aportes-notificaciones-pago-sin-aplicar-resuelto, 1",
        "publicidad-notificaciones-reclamo-de-entrega-abierto, 1",
        "publicidad-notificaciones-reclamo-de-entrega-terminado, 3"
    })
    @DisplayName("pactos en camino (dobles declarados): cada ejemplo avisa a quien le toca, con plantillas que existen")
    void pactosEnCamino(String nombre, int personas) throws IOException {
        JsonNode pacto = json(Path.of("src/test/resources/pactos-en-camino/" + nombre + ".json"));

        var movimiento = leer(pacto.path("topico").asText(), pacto.path("ejemplo"));

        assertThat(movimiento.avisos()).hasSize(personas);
        sePuedenEscribir(movimiento);
    }

    @Test
    @DisplayName("pacto del fin del pasanaku (el de grupos): avisa a cada persona que seguia en el")
    void pactoDelCicloCerrado() throws IOException {
        JsonNode pacto = pacto("grupos-notificaciones-ciclo-cerrado");

        var movimiento = leer(pacto.path("topico").asText(), pacto.path("ejemplo"));

        assertThat(movimiento.avisos())
                .extracting(a -> a.tipo())
                .containsExactly("PASANAKU_TERMINADO", "PASANAKU_TERMINADO");
        sePuedenEscribir(movimiento);
    }

    @Test
    @DisplayName(
            "reparto: la devolucion a quien se retiro tiene su texto, y un tipo desconocido va a la cola de fallos")
    void tiposDeReparto() throws IOException {
        JsonNode doble = json(
                Path.of("src/test/resources/pactos-en-camino/nucleo-financiero-notificaciones-reparto-pagado.json"));
        ObjectNode cuerpo = doble.path("ejemplo").deepCopy();
        cuerpo.put("tipo", "DEVOLUCION");
        var movimiento = leer(doble.path("topico").asText(), cuerpo);
        assertThat(movimiento.avisos()).extracting(a -> a.tipo()).containsExactly("REPARTO_DEVOLUCION");
        sePuedenEscribir(movimiento);

        cuerpo.put("tipo", "OTRO");
        assertThatThrownBy(() -> leer(doble.path("topico").asText(), cuerpo))
                .isInstanceOf(IllegalArgumentException.class);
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

    @ParameterizedTest
    @ValueSource(strings = {"solicitado", "pagado", "rechazado"})
    @DisplayName("retiro de un negocio: tiene sus plantillas; un titular desconocido o ausente se rechaza")
    void retiroDelNegocio(String paso) throws IOException {
        JsonNode pacto = pacto("nucleo-financiero-notificaciones-retiro-" + paso);
        String tema = pacto.path("topico").asText();
        ObjectNode cuerpo = pacto.path("ejemplo").deepCopy();

        cuerpo.put("titularTipo", "NEGOCIO");
        var movimiento = leer(tema, cuerpo);
        assertThat(movimiento.avisos()).singleElement().satisfies(a -> assertThat(a.tipo())
                .startsWith("RETIRO_DEL_NEGOCIO_"));
        sePuedenEscribir(movimiento);

        cuerpo.put("titularTipo", "OTRO");
        assertThatThrownBy(() -> leer(tema, cuerpo)).isInstanceOf(IllegalArgumentException.class);
        cuerpo.remove("titularTipo");
        assertThatThrownBy(() -> leer(tema, cuerpo)).isInstanceOf(IllegalArgumentException.class);
    }
}
