package bo.aportaya.notificaciones.consumo;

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
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;

/** La mitad consumidora del pacto {@code entregas-notificaciones-desembolso-devuelto.json}, contra su propio ejemplo. */
class ConsumidorDeEntregaDevueltaKafkaTest {

    private static ObjectNode ejemplo() throws IOException {
        Path raiz = Path.of("").toAbsolutePath();
        while (!Files.isDirectory(raiz.resolve("contratos/pactos"))) {
            raiz = raiz.getParent();
        }
        JsonNode pacto = new ObjectMapper()
                .readTree(Files.readString(
                        raiz.resolve("contratos/pactos/entregas-notificaciones-desembolso-devuelto.json")));
        return (ObjectNode) pacto.get("ejemplo");
    }

    private static ConsumerRecord<String, String> registro(JsonNode cuerpo) {
        var r = new ConsumerRecord<>("aportaya.entregas.desembolso_devuelto", 0, 0L, "k", cuerpo.toString());
        r.headers().add("event_id", UUID.randomUUID().toString().getBytes(StandardCharsets.UTF_8));
        return r;
    }

    @Test
    @DisplayName("correcto: lee el ejemplo del pacto; sin usuarioId queda sin destinatario")
    void elEjemplo() throws IOException {
        var hecho = ConsumidorDeEntregaDevueltaKafka.leer(registro(ejemplo()));
        assertThat(hecho.usuarioId()).isPresent();
        assertThat(hecho.monto()).isEqualByComparingTo("1500.00");
        assertThat(hecho.motivo()).isEqualTo("CUENTA_CERRADA");

        ObjectNode sin = ejemplo();
        sin.remove("usuarioId");
        assertThat(ConsumidorDeEntregaDevueltaKafka.leer(registro(sin)).usuarioId())
                .isEmpty();
    }

    @Test
    @DisplayName("invalido: sin orden, sin motivo, con un importe negativo o en otra moneda se rechaza")
    void invalido() throws IOException {
        for (String falta : new String[] {"ordenId", "motivo", "monto", "moneda"}) {
            ObjectNode cuerpo = ejemplo();
            cuerpo.remove(falta);
            assertThatThrownBy(() -> ConsumidorDeEntregaDevueltaKafka.leer(registro(cuerpo)))
                    .as(falta)
                    .isInstanceOf(IllegalArgumentException.class);
        }
        for (ObjectNode malo :
                new ObjectNode[] {ejemplo().put("monto", "-1.00"), ejemplo().put("moneda", "XXX")}) {
            assertThatThrownBy(() -> ConsumidorDeEntregaDevueltaKafka.leer(registro(malo)))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Test
    @DisplayName("limite: no tiene interruptor: que la plata volvio se avisa en todos los entornos")
    void siempreEncendido() {
        assertThat(ConsumidorDeEntregaDevueltaKafka.class.isAnnotationPresent(ConditionalOnProperty.class))
                .isFalse();
    }
}
