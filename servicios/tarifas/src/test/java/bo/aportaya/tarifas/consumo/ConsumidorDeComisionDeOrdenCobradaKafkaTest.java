package bo.aportaya.tarifas.consumo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * H3.S8.M3 · el borde con Kafka de {@code aportes.comision_de_orden_cobrada}, sin broker, contra el ejemplo del pacto
 * {@code contratos/pactos/aportes-tarifas-comision-cobrada.json} (el MISMO archivo que verifica el productor, en
 * {@code AvisoDeComisionCobradaContratoTest} de aportes). Tres niveles: correcto, limite e invalido. No cubre el broker real.
 */
class ConsumidorDeComisionDeOrdenCobradaKafkaTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final UUID EVENTO = UUID.randomUUID();
    private static final UUID CORRELACION = UUID.randomUUID();
    private static final String[] CABECERAS = {"event_id", EVENTO.toString(), "correlation_id", CORRELACION.toString()};

    private static JsonNode pacto() throws IOException {
        Path p = Path.of("").toAbsolutePath();
        while (p != null && !Files.isRegularFile(p.resolve("contratos/pactos/aportes-tarifas-comision-cobrada.json"))) {
            p = p.getParent();
        }
        assertThat(p).as("el pacto existe").isNotNull();
        return JSON.readTree(Files.readString(
                p.resolve("contratos/pactos/aportes-tarifas-comision-cobrada.json"), StandardCharsets.UTF_8));
    }

    private static ConsumerRecord<String, String> registro(String cuerpo, String... cabeceras) {
        var r = new ConsumerRecord<>("aportaya.aportes.comision_de_orden_cobrada", 0, 0L, "clave", cuerpo);
        for (int i = 0; i < cabeceras.length; i += 2) {
            r.headers().add(cabeceras[i], cabeceras[i + 1].getBytes(StandardCharsets.UTF_8));
        }
        return r;
    }

    private static String sin(JsonNode ejemplo, String campo) {
        ObjectNode copia = ((ObjectNode) ejemplo).deepCopy();
        copia.remove(campo);
        return copia.toString();
    }

    private static String con(JsonNode ejemplo, String campo, String valor) {
        ObjectNode copia = ((ObjectNode) ejemplo).deepCopy();
        copia.put(campo, valor);
        return copia.toString();
    }

    @Test
    @DisplayName(
            "pacto · correcto: el consumidor entiende el ejemplo que publica aportes (orden, pago, cotizacion, importe, hora)")
    void correcto() throws IOException {
        JsonNode pacto = pacto();
        JsonNode ej = pacto.path("ejemplo");

        var leido = ConsumidorDeComisionDeOrdenCobradaKafka.leer(registro(ej.toString(), CABECERAS));

        assertThat(leido.eventoId()).isEqualTo(EVENTO);
        assertThat(leido.correlationId()).isEqualTo(CORRELACION);
        assertThat(leido.ordenId().toString()).isEqualTo(ej.path("ordenId").asText());
        assertThat(leido.pagoId().toString()).isEqualTo(ej.path("pagoId").asText());
        assertThat(leido.grupoId().toString()).isEqualTo(ej.path("grupoId").asText());
        assertThat(leido.usuarioId().toString()).isEqualTo(ej.path("usuarioId").asText());
        assertThat(leido.cotizacionId().toString())
                .isEqualTo(ej.path("cotizacionId").asText());
        assertThat(leido.monto()).isEqualTo(Dinero.de("12.50", Moneda.BOB));
        assertThat(leido.cobradoEn().toInstant().toString()).isEqualTo("2026-12-10T12:01:00Z");
        // Lo que el consumidor exige esta declarado en el pacto, y el ejemplo lo trae todo.
        for (JsonNode campo : pacto.path("consumidorExige")) {
            assertThat(ej.has(campo.asText())).as(campo.asText()).isTrue();
        }
        assertThat(pacto.path("topico").asText()).isEqualTo("aportaya.aportes.comision_de_orden_cobrada");
    }

    @Test
    @DisplayName(
            "pacto · limite: campos de mas no rompen la lectura; un importe de una cifra o con ceros a la izquierda se lee exacto")
    void camposDeMasYDecimales() throws IOException {
        ObjectNode ej = ((ObjectNode) pacto().path("ejemplo")).deepCopy();
        ej.put("campoNuevo", "x");
        ej.put("monto", "0.01");
        var leido = ConsumidorDeComisionDeOrdenCobradaKafka.leer(registro(ej.toString(), CABECERAS));
        assertThat(leido.monto()).isEqualTo(Dinero.de("0.01", Moneda.BOB));
        // El offset distinto de UTC se respeta como instante.
        ej.put("cobradoEn", "2026-12-10T08:01:00-04:00");
        assertThat(ConsumidorDeComisionDeOrdenCobradaKafka.leer(registro(ej.toString(), CABECERAS))
                        .cobradoEn()
                        .toInstant()
                        .toString())
                .isEqualTo("2026-12-10T12:01:00Z");
    }

    @Test
    @DisplayName(
            "pacto · invalido: sin cabeceras, sin un campo exigido, UUID roto, importe cero/negativo/mal formado, moneda desconocida, hora ilegible o JSON roto se RECHAZA")
    void invalido() throws IOException {
        JsonNode pacto = pacto();
        JsonNode ej = pacto.path("ejemplo");
        String bueno = ej.toString();

        assertThatThrownBy(() -> ConsumidorDeComisionDeOrdenCobradaKafka.leer(
                        registro(bueno, "correlation_id", CORRELACION.toString())))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() ->
                        ConsumidorDeComisionDeOrdenCobradaKafka.leer(registro(bueno, "event_id", EVENTO.toString())))
                .isInstanceOf(IllegalArgumentException.class);
        for (JsonNode campo : pacto.path("consumidorExige")) {
            assertThatThrownBy(() ->
                            ConsumidorDeComisionDeOrdenCobradaKafka.leer(registro(sin(ej, campo.asText()), CABECERAS)))
                    .as("sin %s", campo.asText())
                    .isInstanceOf(IllegalArgumentException.class);
        }
        for (String[] malo : new String[][] {
            {"ordenId", "no-es-uuid"},
            {"pagoId", ""},
            {"cotizacionId", "123"},
            {"monto", "0.00"},
            {"monto", "-3.00"},
            {"monto", "doce"},
            {"monto", ""},
            {"moneda", "EUR"},
            {"moneda", ""},
            {"cobradoEn", "ayer"},
        }) {
            assertThatThrownBy(() -> ConsumidorDeComisionDeOrdenCobradaKafka.leer(
                            registro(con(ej, malo[0], malo[1]), CABECERAS)))
                    .as("%s=%s", malo[0], malo[1])
                    .isInstanceOf(IllegalArgumentException.class);
        }
        // Un importe que viaja como number (no como cadena decimal) no se acepta: 91.1.1.
        ObjectNode comoNumero = ((ObjectNode) ej).deepCopy();
        comoNumero.put("monto", 12.5);
        assertThatThrownBy(
                        () -> ConsumidorDeComisionDeOrdenCobradaKafka.leer(registro(comoNumero.toString(), CABECERAS)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ConsumidorDeComisionDeOrdenCobradaKafka.leer(registro("no es json", CABECERAS)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ConsumidorDeComisionDeOrdenCobradaKafka.leer(registro("[1]", CABECERAS)))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
