package bo.aportaya.notificaciones.consumo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * B-58 · el borde de notificaciones contra lo que el productor REAL de aportes emitio, no contra el ejemplo del pacto.
 *
 * <p>Las cargas de {@code contrato-real/aportes-aporte-cobrado-capturado.json} las escribio el codigo de produccion de
 * aportes ({@code CU21CobrarAporte} → {@code AvisoDeAporteCobrado} → outbox), capturadas del {@code INSERT} en
 * {@code aportes.evento_dominio} durante {@code CU21EventoDeAporteTest}. El relevo publica esa columna tal cual como
 * valor del mensaje, con {@code event_id} y {@code correlation_id} en cabeceras (lo que aca arma {@link #registro}).
 * Los datos son sinteticos (fixtura de aportes).
 */
class ConsumidorContraProductorRealTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final UUID EVENTO = UUID.randomUUID();
    private static final UUID CORRELACION = UUID.randomUUID();

    private static List<ObjectNode> capturados() throws IOException {
        try (InputStream in = ConsumidorContraProductorRealTest.class.getResourceAsStream(
                "/contrato-real/aportes-aporte-cobrado-capturado.json")) {
            assertThat(in)
                    .as("la captura del productor real esta en los recursos de prueba")
                    .isNotNull();
            var lista = new ArrayList<ObjectNode>();
            JSON.readTree(in).get("eventos").forEach(e -> lista.add((ObjectNode) e));
            return lista;
        }
    }

    private static List<ObjectNode> conRotulo(boolean con) throws IOException {
        return capturados().stream()
                .filter(e -> e.hasNonNull("grupoNombre") == con)
                .toList();
    }

    private static ConsumerRecord<String, String> registro(String cuerpo) {
        var r = new ConsumerRecord<String, String>("aportaya.aportes.aporte_cobrado", 0, 0L, "clave", cuerpo);
        r.headers().add("event_id", EVENTO.toString().getBytes(StandardCharsets.UTF_8));
        r.headers().add("correlation_id", CORRELACION.toString().getBytes(StandardCharsets.UTF_8));
        return r;
    }

    @Test
    @DisplayName(
            "correcto: cada cobro v2 que emitio aportes real se lee con pago, usuario, importe con moneda, tipo y el"
                    + " rotulo (grupo y periodo) tal cual")
    void elCobroRealConRotuloSeLee() throws IOException {
        List<ObjectNode> v2 = conRotulo(true);
        assertThat(v2).as("la captura trae cobros v2 del productor real").isNotEmpty();
        for (ObjectNode real : v2) {
            var cobro = ConsumidorDeAvisosDelCicloKafka.leerCobro(registro(real.toString()));
            assertThat(cobro.eventoId()).isEqualTo(EVENTO);
            assertThat(cobro.pagoId())
                    .isEqualTo(UUID.fromString(real.get("pagoId").asText()));
            assertThat(cobro.usuarioId())
                    .isEqualTo(UUID.fromString(real.get("usuarioId").asText()));
            assertThat(cobro.monto())
                    .isEqualByComparingTo(new BigDecimal(real.get("monto").asText()));
            assertThat(cobro.moneda()).isEqualTo(real.get("moneda").asText());
            assertThat(cobro.tipo()).isEqualTo(real.get("tipo").asText());
            assertThat(cobro.rotulo().grupoNombre())
                    .isEqualTo(real.get("grupoNombre").asText());
            assertThat(cobro.rotulo().periodoNumero())
                    .isEqualTo(real.get("periodoNumero").asInt());
        }
    }

    @Test
    @DisplayName("correcto: el productor real emite todo lo que el pacto aportes-notificaciones exige al consumidor")
    void elCobroRealTraeLoQueElPactoExige() throws IOException {
        Path raiz = Path.of("").toAbsolutePath();
        while (raiz != null && !Files.isDirectory(raiz.resolve("contratos/pactos"))) {
            raiz = raiz.getParent();
        }
        assertThat(raiz).isNotNull();
        JsonNode pacto = JSON.readTree(
                Files.readString(raiz.resolve("contratos/pactos/aportes-notificaciones-aporte-cobrado.json")));
        for (ObjectNode real : capturados()) {
            for (JsonNode exigido : pacto.path("consumidorExige")) {
                assertThat(real.hasNonNull(exigido.asText()))
                        .as("el cobro real trae " + exigido.asText())
                        .isTrue();
            }
        }
    }

    @Test
    @DisplayName(
            "limite: un cobro real sin rotulo (grupos no lo informo) se lee sin rotulo, y un recargo real se lee con su"
                    + " tipo (no es el aporte que se avisa)")
    void elCobroRealSinRotuloYElRecargo() throws IOException {
        List<ObjectNode> v1 = conRotulo(false);
        assertThat(v1)
                .as("la captura trae cobros sin rotulo del productor real")
                .isNotEmpty();
        for (ObjectNode real : v1) {
            assertThat(ConsumidorDeAvisosDelCicloKafka.leerCobro(registro(real.toString()))
                            .rotulo())
                    .isNull();
        }
        var recargos = capturados().stream()
                .filter(e -> "RECARGO_MORA".equals(e.path("tipo").asText()))
                .toList();
        assertThat(recargos).as("la captura trae recargos del productor real").isNotEmpty();
        for (ObjectNode real : recargos) {
            assertThat(ConsumidorDeAvisosDelCicloKafka.leerCobro(registro(real.toString()))
                            .tipo())
                    .isEqualTo("RECARGO_MORA");
        }
    }

    @Test
    @DisplayName(
            "invalido: un cobro real con el rotulo partido o un periodo cero se rechaza con IllegalArgumentException"
                    + " (cola muerta), no se adivina")
    void rechazaElCobroRealConRotuloRoto() throws IOException {
        ObjectNode sinPeriodo = conRotulo(true).get(0).deepCopy();
        sinPeriodo.remove("periodoNumero");
        assertThatThrownBy(() -> ConsumidorDeAvisosDelCicloKafka.leerCobro(registro(sinPeriodo.toString())))
                .isInstanceOf(IllegalArgumentException.class);

        ObjectNode periodoCero = conRotulo(true).get(0).deepCopy();
        periodoCero.put("periodoNumero", 0);
        assertThatThrownBy(() -> ConsumidorDeAvisosDelCicloKafka.leerCobro(registro(periodoCero.toString())))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
