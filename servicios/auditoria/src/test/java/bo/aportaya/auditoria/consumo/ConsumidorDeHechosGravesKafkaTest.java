package bo.aportaya.auditoria.consumo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.auditoria.dominio.HechoGrave;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.kafka.annotation.KafkaListener;

/** CU-159 · Que se escuchan los cinco hechos del pacto y que un mensaje sin sobre se rechaza en vez de perderse. */
class ConsumidorDeHechosGravesKafkaTest {

    private static ConsumerRecord<String, String> mensaje(String tipo, String clave) {
        var r = new ConsumerRecord<>("aportaya." + tipo, 0, 0L, clave, "{}");
        cabecera(r, "event_id", UUID.randomUUID().toString());
        cabecera(r, "correlation_id", UUID.randomUUID().toString());
        cabecera(r, "type", tipo);
        return r;
    }

    private static void cabecera(ConsumerRecord<String, String> r, String nombre, String valor) {
        r.headers().add(nombre, valor.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    @DisplayName("pacto: los temas que escucha, los del pacto y los que sabe explicar son los mismos cinco")
    void losMismosCinco() throws Exception {
        var escucha = ConsumidorDeHechosGravesKafka.class
                .getDeclaredMethod("alRecibir", ConsumerRecord.class)
                .getAnnotation(KafkaListener.class)
                .topics();
        var delPacto = new java.util.ArrayList<String>();
        for (JsonNode h : pacto().path("hechos")) {
            delPacto.add(h.path("topico").asText());
        }
        assertThat(escucha).containsExactlyInAnyOrderElementsOf(delPacto);
        assertThat(Arrays.stream(HechoGrave.values()).map(h -> "aportaya." + h.evento()))
                .containsExactlyInAnyOrder(escucha);
    }

    @Test
    @DisplayName("lee del sobre el hecho, el registro afectado y sus identificadores")
    void lee() {
        UUID registro = UUID.randomUUID();
        for (var hecho : HechoGrave.values()) {
            var leido = ConsumidorDeHechosGravesKafka.leer(mensaje(hecho.evento(), registro.toString()));
            assertThat(leido.tipo()).isEqualTo(hecho);
            assertThat(leido.agregadoId()).isEqualTo(registro);
        }
    }

    @Test
    @DisplayName("rechaza un tipo ajeno, una clave ausente o ilegible y un mensaje sin sobre")
    void rechaza() {
        String clave = UUID.randomUUID().toString();
        var sinSobre = new ConsumerRecord<>("aportaya.transparencia.cadena_rota", 0, 0L, clave, "{}");
        for (var malo : java.util.List.of(
                mensaje("transparencia.cadena_verificada", clave),
                mensaje("transparencia.cadena_rota", null),
                mensaje("transparencia.cadena_rota", "no-es-uuid"),
                sinSobre)) {
            assertThatThrownBy(() -> ConsumidorDeHechosGravesKafka.leer(malo))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Test
    @DisplayName("rechaza: ningún texto del incidente promete algo que no se sabe ni pasa del largo de la columna")
    void losTextosEntran() {
        for (var hecho : HechoGrave.values()) {
            assertThat(hecho.titulo()).hasSizeLessThanOrEqualTo(160);
            assertThat(hecho.sistema()).isIn("transparencia", "nucleo-financiero", "tarifas");
            assertThat(hecho.severidad()).isIn("SEV1", "SEV2");
        }
    }

    private static JsonNode pacto() throws IOException {
        Path raiz = Path.of("").toAbsolutePath();
        String archivo = "contratos/pactos/servicios-auditoria-hechos-graves.json";
        while (raiz != null && !Files.isRegularFile(raiz.resolve(archivo))) {
            raiz = raiz.getParent();
        }
        return new ObjectMapper().readTree(Files.readString(raiz.resolve(archivo), StandardCharsets.UTF_8));
    }
}
