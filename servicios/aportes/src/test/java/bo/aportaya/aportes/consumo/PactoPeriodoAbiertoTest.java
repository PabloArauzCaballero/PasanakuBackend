package bo.aportaya.aportes.consumo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.Moneda;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * R8-01 · la mitad consumidora del pacto {@code contratos/pactos/grupos-aportes-periodo-abierto.json}: el MISMO archivo que
 * verifica el productor ({@code CU21PeriodoAbiertoEventoTest} de grupos). Si grupos cambia la forma del evento, cambia el
 * pacto, y esta prueba deja de leerlo. Tambien los rechazos del borde. No cubre el broker real ni el contenedor de listeners.
 */
class PactoPeriodoAbiertoTest {

    private static final String PACTO = "contratos/pactos/grupos-aportes-periodo-abierto.json";

    private static JsonNode pacto() throws IOException {
        Path p = Path.of("").toAbsolutePath();
        while (p != null && !Files.isRegularFile(p.resolve(PACTO))) {
            p = p.getParent();
        }
        assertThat(p).as("el pacto existe").isNotNull();
        return new ObjectMapper().readTree(Files.readString(p.resolve(PACTO), StandardCharsets.UTF_8));
    }

    private static ConsumerRecord<String, String> registro(JsonNode cuerpo, boolean conCabeceras) {
        var r = new ConsumerRecord<>("aportaya.grupos.periodo_abierto", 0, 0L, "clave", cuerpo.toString());
        if (conCabeceras) {
            r.headers().add("event_id", UUID.randomUUID().toString().getBytes(StandardCharsets.UTF_8));
            r.headers().add("correlation_id", UUID.randomUUID().toString().getBytes(StandardCharsets.UTF_8));
        }
        return r;
    }

    @Test
    @DisplayName("el consumidor lee el ejemplo del pacto entero: periodo 2 ABIERTO, fechas y dos cupos con Bs 500,00")
    void leeElEjemploDelPacto() throws IOException {
        JsonNode pacto = pacto();
        assertThat(pacto.get("topico").asText()).isEqualTo("aportaya.grupos.periodo_abierto");
        assertThat(pacto.get("consumidor").asText()).isEqualTo("aportes");
        JsonNode ejemplo = pacto.get("ejemplo");

        var abierto = ConsumidorDePeriodoAbiertoKafka.leer(registro(ejemplo, true));

        var p = abierto.periodo();
        assertThat(p.periodoId())
                .isEqualTo(UUID.fromString(ejemplo.get("periodoId").asText()));
        assertThat(p.grupoId()).isEqualTo(UUID.fromString(ejemplo.get("grupoId").asText()));
        assertThat(p.numero()).isEqualTo(2);
        assertThat(p.estado()).isEqualTo("ABIERTO");
        assertThat(p.fechaLimitePago()).isEqualTo(LocalDate.parse("2026-12-31"));
        assertThat(p.fechaFinGracia()).isEqualTo(LocalDate.parse("2027-01-03"));
        assertThat(p.cupos()).hasSize(ejemplo.get("cupos").size());
        assertThat(p.cupos()).allSatisfy(c -> {
            assertThat(c.montoEsperado().monto()).isEqualByComparingTo(new BigDecimal("500.00"));
            assertThat(c.montoEsperado().moneda()).isEqualTo(Moneda.BOB);
        });
        // El primero trae a la persona; el segundo es como los eventos de antes, sin ella.
        assertThat(p.cupos().get(0).usuarioId()).contains(UUID.fromString("e0000000-0000-4000-8000-000000000031"));
        assertThat(p.cupos().get(1).usuarioId()).isEmpty();
        for (JsonNode exigido : pacto.get("consumidorExige")) {
            String ruta = exigido.asText().replace(" (no vacio)", "").replace("[]", "");
            JsonNode nodo = ejemplo;
            for (String paso : ruta.split("\\.")) {
                nodo = nodo.isArray() ? nodo.get(0).get(paso) : nodo.get(paso);
            }
            assertThat(nodo).as(ruta).isNotNull();
        }
    }

    @Test
    @DisplayName("un usuarioId mal formado no frena las cuotas: el cupo se lee igual, sin decir de quien es")
    void usuarioIdMalFormado() throws IOException {
        ObjectNode malo = pacto().get("ejemplo").deepCopy();
        ((ObjectNode) malo.get("cupos").get(0)).put("usuarioId", "no-es-un-uuid");

        var cupos = ConsumidorDePeriodoAbiertoKafka.leer(registro(malo, true))
                .periodo()
                .cupos();

        assertThat(cupos).hasSize(malo.get("cupos").size());
        assertThat(cupos.get(0).usuarioId()).isEmpty();
        assertThat(cupos.get(0).montoEsperado().monto()).isEqualByComparingTo("500.00");
    }

    @Test
    @DisplayName("un mensaje sin cabeceras, sin cupos o con un importe ilegible se rechaza en el borde")
    void rechazosDelBorde() throws IOException {
        JsonNode ejemplo = pacto().get("ejemplo");
        assertThatThrownBy(() -> ConsumidorDePeriodoAbiertoKafka.leer(registro(ejemplo, false)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("event_id");

        ObjectNode sinCupos = ejemplo.deepCopy();
        sinCupos.remove("cupos");
        assertThatThrownBy(() -> ConsumidorDePeriodoAbiertoKafka.leer(registro(sinCupos, true)))
                .isInstanceOf(IllegalArgumentException.class);

        ObjectNode importeMalo = ejemplo.deepCopy();
        ((ObjectNode) importeMalo.get("cupos").get(0).get("montoEsperado")).put("monto", "500.001");
        assertThatThrownBy(() -> ConsumidorDePeriodoAbiertoKafka.leer(registro(importeMalo, true)))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
