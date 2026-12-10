package bo.aportaya.garantia.consumo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.kafka.annotation.KafkaListener;

/** R19-02 · el borde con Kafka de {@code aportes.cuota_en_mora}: lee el pacto y rechaza lo que no puede leer. */
class ConsumidorDeCuotasEnMoraKafkaTest {

    private static final String PACTO = "contratos/pactos/aportes-garantia-cuota-en-mora.json";

    private static ConsumerRecord<String, String> registro(String cuerpo) {
        var r = new ConsumerRecord<>("aportaya.aportes.cuota_en_mora", 0, 0L, "clave", cuerpo);
        r.headers().add("event_id", UUID.randomUUID().toString().getBytes(StandardCharsets.UTF_8));
        r.headers().add("correlation_id", UUID.randomUUID().toString().getBytes(StandardCharsets.UTF_8));
        return r;
    }

    private static JsonNode pacto() throws IOException {
        Path raiz = Path.of("").toAbsolutePath();
        while (raiz != null && !Files.isRegularFile(raiz.resolve(PACTO))) {
            raiz = raiz.getParent();
        }
        assertThat(raiz).as("el pacto esta en el repositorio").isNotNull();
        return new ObjectMapper().readTree(Files.readString(raiz.resolve(PACTO), StandardCharsets.UTF_8));
    }

    @Test
    @DisplayName(
            "pacto con aportes · consumidor: lee el ejemplo de cuota_en_mora con la obligacion, el titular y el saldo")
    void pactoConAportes() throws IOException {
        JsonNode pacto = pacto();
        JsonNode ejemplo = pacto.path("ejemplo");

        var e = ConsumidorDeCuotasEnMoraKafka.leer(registro(ejemplo.toString()));

        assertThat(e.obligacionId().toString())
                .isEqualTo(ejemplo.path("obligacionId").asText());
        assertThat(e.participanteId().toString())
                .isEqualTo(ejemplo.path("participanteId").asText());
        assertThat(e.montoPendiente().monto().toPlainString())
                .isEqualTo(ejemplo.path("montoPendiente").asText());
        assertThat(e.montoPendiente().moneda().name())
                .isEqualTo(ejemplo.path("moneda").asText());
        assertThat(e.diasMora()).isEqualTo(ejemplo.path("diasMora").asInt());
        for (JsonNode campo : pacto.path("consumidorExige")) {
            assertThat(ejemplo.has(campo.asText())).as(campo.asText()).isTrue();
        }
        assertThat(pacto.path("topico").asText()).isEqualTo("aportaya.aportes.cuota_en_mora");
        assertThat(pacto.path("consumidor").asText()).isEqualTo("garantia");
    }

    @ParameterizedTest
    @ValueSource(strings = {"obligacionId", "participanteId", "grupoId", "montoPendiente", "moneda", "diasMora"})
    @DisplayName("rechaza: un evento al que le falta un campo exigido no se lee")
    void faltaUnCampo(String campo) throws IOException {
        ObjectNode cuerpo = (ObjectNode) pacto().path("ejemplo").deepCopy();
        cuerpo.remove(campo);
        assertThatThrownBy(() -> ConsumidorDeCuotasEnMoraKafka.leer(registro(cuerpo.toString())))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"0.00", "-5.00", "1.234"})
    @DisplayName("rechaza: un saldo no positivo o con mas de dos decimales no abre expediente")
    void saldoInvalido(String monto) throws IOException {
        ObjectNode cuerpo = (ObjectNode) pacto().path("ejemplo").deepCopy();
        cuerpo.put("montoPendiente", monto);
        assertThatThrownBy(() -> ConsumidorDeCuotasEnMoraKafka.leer(registro(cuerpo.toString())))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName(
            "H2.S1.M9 · lee el finDeGracia opcional del pacto (aportes 2.4.0); un aviso anterior sin el se lee con null")
    void finDeGracia() throws IOException {
        ObjectNode con = (ObjectNode) pacto().path("ejemplo").deepCopy();
        assertThat(ConsumidorDeCuotasEnMoraKafka.leer(registro(con.toString())).finDeGracia())
                .isEqualTo(java.time.LocalDate.parse(con.path("finDeGracia").asText()));

        ObjectNode sin = con.deepCopy();
        sin.remove("finDeGracia");
        assertThat(ConsumidorDeCuotasEnMoraKafka.leer(registro(sin.toString())).finDeGracia())
                .isNull();
    }

    @Test
    @DisplayName("H2.S1.M9 · rechaza: un finDeGracia que no es una fecha ISO no se adivina")
    void finDeGraciaMalFormado() throws IOException {
        ObjectNode cuerpo = (ObjectNode) pacto().path("ejemplo").deepCopy();
        cuerpo.put("finDeGracia", "ayer");

        assertThatThrownBy(() -> ConsumidorDeCuotasEnMoraKafka.leer(registro(cuerpo.toString())))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("finDeGracia");
    }

    @Test
    @DisplayName("rechaza: cero dias de mora no es mora")
    void sinDiasDeMora() throws IOException {
        ObjectNode cuerpo = (ObjectNode) pacto().path("ejemplo").deepCopy();
        cuerpo.put("diasMora", 0);
        assertThatThrownBy(() -> ConsumidorDeCuotasEnMoraKafka.leer(registro(cuerpo.toString())))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("rechaza: sin cabecera event_id no hay idempotencia posible")
    void sinCabecera() throws IOException {
        var r = new ConsumerRecord<>(
                "aportaya.aportes.cuota_en_mora",
                0,
                0L,
                "clave",
                pacto().path("ejemplo").toString());
        assertThatThrownBy(() -> ConsumidorDeCuotasEnMoraKafka.leer(r)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName(
            "R19-02r · el grupo nuevo arranca en earliest: lo que paso a mora mientras el expediente automatico estuvo apagado no se pierde")
    void arrancaEnEarliest() throws NoSuchMethodException {
        KafkaListener escucha = ConsumidorDeCuotasEnMoraKafka.class
                .getMethod("alRecibir", ConsumerRecord.class)
                .getAnnotation(KafkaListener.class);

        assertThat(escucha.properties()).contains("auto.offset.reset=earliest");
    }
}
