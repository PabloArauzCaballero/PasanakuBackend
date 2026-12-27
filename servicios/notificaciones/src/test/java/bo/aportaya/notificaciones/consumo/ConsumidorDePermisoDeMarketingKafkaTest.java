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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** CU-181 · el pacto del permiso de marketing: se lee lo que dice y se rechaza lo que obligaria a adivinar. */
class ConsumidorDePermisoDeMarketingKafkaTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final UUID EVENTO = UUID.randomUUID();

    private static ObjectNode ejemplo() throws IOException {
        Path raiz = Path.of("").toAbsolutePath();
        while (raiz != null && !Files.isDirectory(raiz.resolve("contratos/pactos"))) {
            raiz = raiz.getParent();
        }
        JsonNode pacto = JSON.readTree(Files.readString(
                raiz.resolve("contratos/pactos/identidad-notificaciones-consentimiento-marketing.json")));
        return (ObjectNode) pacto.get("ejemplo");
    }

    private static ConsumerRecord<String, String> registro(String cuerpo) {
        var r = new ConsumerRecord<String, String>("topico", 0, 0L, "clave", cuerpo);
        r.headers().add("event_id", EVENTO.toString().getBytes(StandardCharsets.UTF_8));
        return r;
    }

    @Test
    @DisplayName("Correcto: el ejemplo del pacto se lee entero")
    void pacto() throws IOException {
        var cambio = ConsumidorDePermisoDeMarketingKafka.leer(registro(ejemplo().toString()));

        assertThat(cambio.eventoId()).isEqualTo(EVENTO);
        assertThat(cambio.canal()).isEqualTo("PUSH");
        assertThat(cambio.otorgado()).isTrue();
        assertThat(cambio.ocurridoEn()).isEqualTo("2026-12-25T15:00:00Z");
    }

    @Test
    @DisplayName("Limite: un campo de mas se ignora (el pacto puede crecer)")
    void campoNuevo() throws IOException {
        var con = ejemplo().put("otro", "x");
        assertThat(ConsumidorDePermisoDeMarketingKafka.leer(registro(con.toString()))
                        .otorgado())
                .isTrue();
    }

    @ParameterizedTest(name = "{0} = «{1}» se rechaza")
    @DisplayName("Invalido: sin la decision, o con un campo ilegible, no se adivina")
    @CsvSource({"otorgado, true", "canal, PALOMA", "usuarioId, x", "ocurridoEn, ayer", "versionTexto, ' '"})
    void invalido(String campo, String valor) throws IOException {
        // `otorgado` como texto tambien es invalido: «false» entre comillas no es un no.
        var malo = ejemplo().put(campo, valor).toString();
        assertThatThrownBy(() -> ConsumidorDePermisoDeMarketingKafka.leer(registro(malo)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ConsumidorDePermisoDeMarketingKafka.leer(registro(null)))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
