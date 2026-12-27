package bo.aportaya.aportes.consumo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.aportes.aplicacion.CU21ConfirmarAporte;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * El borde con Kafka de la confirmacion, sin broker, contra {@code contratos/pactos/nucleo-financiero-aportes-aporte-aplicado.json}
 * (el mismo archivo que verifica el productor en {@code CUPactoDelDebitoConAportesTest}).
 */
class ConsumidorDeAportesAplicadosKafkaTest {

    private static final String PACTO = "contratos/pactos/nucleo-financiero-aportes-aporte-aplicado.json";

    private static JsonNode pacto() throws IOException {
        Path p = Path.of("").toAbsolutePath();
        while (!Files.isRegularFile(p.resolve(PACTO))) {
            p = p.getParent();
        }
        return new ObjectMapper().readTree(Files.readString(p.resolve(PACTO)));
    }

    private static ConsumerRecord<String, String> registro(String cuerpo, String evento) {
        var r = new ConsumerRecord<>("aportaya.nucleo_financiero.aporte_aplicado", 0, 0L, "clave", cuerpo);
        if (evento != null) {
            r.headers().add("event_id", evento.getBytes(StandardCharsets.UTF_8));
        }
        r.headers().add("correlation_id", UUID.randomUUID().toString().getBytes(StandardCharsets.UTF_8));
        return r;
    }

    @Test
    @DisplayName("pacto · correcto: entiende el ejemplo que publica nucleo, y los campos que no usa no lo rompen")
    void correcto() throws IOException {
        var pacto = pacto();
        UUID evento = UUID.randomUUID();

        var aviso = ConsumidorDeAportesAplicadosKafka.leer(
                registro(pacto.path("ejemplo").toString(), evento.toString()));

        assertThat(aviso.eventoId()).isEqualTo(evento);
        assertThat(aviso.pagoId().toString())
                .isEqualTo(pacto.path("ejemplo").path("pagoId").asText());
        assertThat(aviso.obligacionId().toString())
                .isEqualTo(pacto.path("ejemplo").path("obligacionId").asText());
        assertThat(pacto.path("topico").asText()).isEqualTo("aportaya.nucleo_financiero.aporte_aplicado");
    }

    @Test
    @DisplayName("pacto · invalido: sin un campo exigido, sin cabecera o ilegible se rechaza, no se ignora")
    void invalido() throws IOException {
        var pacto = pacto();
        for (JsonNode campo : pacto.path("consumidorExige")) {
            ObjectNode sin = pacto.path("ejemplo").deepCopy();
            sin.remove(campo.asText());
            assertThatThrownBy(() -> ConsumidorDeAportesAplicadosKafka.leer(
                            registro(sin.toString(), UUID.randomUUID().toString())))
                    .as(campo.asText())
                    .isInstanceOf(IllegalArgumentException.class);
        }
        assertThatThrownBy(() -> ConsumidorDeAportesAplicadosKafka.leer(
                        registro(pacto.path("ejemplo").toString(), null)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ConsumidorDeAportesAplicadosKafka.leer(registro("{", "x")))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("cuadre · un debito sobre un pago que aca figura rechazado se cuenta aparte, para alertarlo")
    void contradiccion() throws IOException {
        var confirmar = org.mockito.Mockito.mock(CU21ConfirmarAporte.class);
        org.mockito.Mockito.when(confirmar.procesar(org.mockito.ArgumentMatchers.any()))
                .thenReturn(CU21ConfirmarAporte.Resultado.CONTRADICCION);
        var metricas = new SimpleMeterRegistry();

        new ConsumidorDeAportesAplicadosKafka(confirmar, metricas)
                .alRecibir(registro(
                        pacto().get("ejemplo").toString(), UUID.randomUUID().toString()));

        assertThat(metricas.get(ConsumidorDeAportesAplicadosKafka.METRICA)
                        .tag("resultado", "CONTRADICCION")
                        .counter()
                        .count())
                .isEqualTo(1);
    }
}
