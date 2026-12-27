package bo.aportaya.notificaciones.consumo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Condicion 75 · cada resolucion se le avisa a su persona, con el pacto del productor. */
class LecturaDeResolucionesTest {

    private static final Path PACTOS =
            Path.of("").toAbsolutePath().resolve("../../contratos/pactos").normalize();

    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource({
        "cumplimiento-notificaciones-reclamo-respondido, RECLAMO_RESUELTO",
        "cumplimiento-notificaciones-reclamo-prorrogado, RECLAMO_PRORROGADO",
        "cumplimiento-notificaciones-instancia-resuelta, RECLAMO_INSTANCIA_RESUELTA",
        "cumplimiento-notificaciones-diligencia-observada, DOCUMENTOS_FALTANTES",
        "garantia-notificaciones-usuario-restringido, RESTRICCION_POR_DEUDA",
        "garantia-notificaciones-restriccion-levantada, RESTRICCION_POR_DEUDA_LEVANTADA",
        "organizador-notificaciones-sancionado, SANCION_NOTIFICADA",
        "organizador-notificaciones-apelacion-resuelta, SANCION_REVOCADA",
        "identidad-notificaciones-medida-cuenta-propuesta, MEDIDA_DE_CUENTA_ABIERTA",
        "identidad-notificaciones-medida-cuenta-decidida, MEDIDA_DE_CUENTA_CONFIRMADA",
        "identidad-notificaciones-medida-cuenta-revocada, MEDIDA_DE_CUENTA_SIN_EFECTO",
        "identidad-notificaciones-medida-cuenta-firme, MEDIDA_DE_CUENTA_FIRME",
        "identidad-notificaciones-medida-cuenta-entrega-liberada, ENTREGA_LIBERADA"
    })
    @DisplayName("pacto: avisa a su persona, con textos que existen y sin el motivo; sin persona no avisa a nadie")
    void pactos(String nombre, String tipo) throws IOException {
        JsonNode pacto = pacto(nombre);
        ObjectNode cuerpo = pacto.path("ejemplo").deepCopy();

        var movimiento = leer(pacto, cuerpo);

        assertThat(movimiento.avisos()).singleElement().satisfies(a -> {
            assertThat(a.tipo()).isEqualTo(tipo);
            assertThat(a.usuarioId()).hasToString(cuerpo.path("usuarioId").asText());
            assertThat(a.variables().values()).doesNotContain("sintetico", "800.00", "LIMITADO");
        });
        LecturaDeMovimientosTest.sePuedenEscribir(movimiento);

        cuerpo.remove("usuarioId");
        assertThat(leer(pacto, cuerpo).avisos()).isEmpty();
    }

    @ParameterizedTest(name = "{0}: {1}={2} -> {3}")
    @CsvSource({
        "organizador-notificaciones-apelacion-resuelta, estadoDeLaSancion, VIGENTE, SANCION_CONFIRMADA",
        "identidad-notificaciones-medida-cuenta-decidida, resultado, DESESTIMADA, MEDIDA_DE_CUENTA_SIN_EFECTO"
    })
    @DisplayName("limite: el otro resultado tiene su propio texto")
    void elOtroResultado(String nombre, String campo, String valor, String tipo) throws IOException {
        ObjectNode cuerpo = pacto(nombre).path("ejemplo").deepCopy();
        cuerpo.put(campo, valor);

        var movimiento = leer(pacto(nombre), cuerpo);

        assertThat(movimiento.avisos()).extracting(a -> a.tipo()).containsExactly(tipo);
        LecturaDeMovimientosTest.sePuedenEscribir(movimiento);
    }

    @ParameterizedTest
    @CsvSource({
        "cumplimiento-notificaciones-reclamo-respondido, resultado",
        "cumplimiento-notificaciones-reclamo-prorrogado, prorrogaHasta",
        "garantia-notificaciones-usuario-restringido, vigenteHasta",
        "organizador-notificaciones-sancionado, tipo",
        "organizador-notificaciones-apelacion-resuelta, estadoDeLaSancion",
        "identidad-notificaciones-medida-cuenta-decidida, resultado"
    })
    @DisplayName("invalido: un valor fuera del pacto va a la cola de fallos, no se adivina")
    void fueraDelPacto(String nombre, String campo) throws IOException {
        ObjectNode cuerpo = pacto(nombre).path("ejemplo").deepCopy();
        cuerpo.put(campo, "OTRO");

        assertThatThrownBy(() -> leer(pacto(nombre), cuerpo)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("limite: una decision anterior al pacto no dice que se decidio y no avisa a nadie")
    void decisionSinResultado() throws IOException {
        JsonNode pacto = pacto("identidad-notificaciones-medida-cuenta-decidida");
        ObjectNode cuerpo = pacto.path("ejemplo").deepCopy();
        cuerpo.remove("resultado");

        assertThat(leer(pacto, cuerpo).avisos()).isEmpty();
    }

    @Test
    @DisplayName("limite: sin fecha de fin lo dice; la de antes del pacto no se avisa, porque no se sabria si ya se levanto")
    void restriccionSinFin() throws IOException {
        JsonNode pacto = pacto("garantia-notificaciones-usuario-restringido");
        ObjectNode cuerpo = pacto.path("ejemplo").deepCopy();
        cuerpo.put("vigenteHasta", "INDEFINIDA");

        assertThat(leer(pacto, cuerpo).avisos())
                .singleElement()
                .satisfies(a -> assertThat(a.variables()).containsEntry("vigencia", "por ahora, sin fecha de fin"));

        cuerpo.remove("restriccionId");
        assertThat(leer(pacto, cuerpo).avisos()).isEmpty();
    }

    private static Movimiento leer(JsonNode pacto, JsonNode cuerpo) {
        return MovimientosDeEnsayo.leerResolucion(
                pacto.path("tipo").asText(), UUID.randomUUID(), UUID.randomUUID(), Instant.now(), cuerpo.toString());
    }

    private static JsonNode pacto(String nombre) throws IOException {
        return new ObjectMapper().readTree(Files.readString(PACTOS.resolve(nombre + ".json")));
    }
}
