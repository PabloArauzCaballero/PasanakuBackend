package bo.aportaya.notificaciones.consumo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.notificaciones.aplicacion.AnotarCuentaRestringida;
import bo.aportaya.notificaciones.dominio.AccesoDeLaCuenta;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** El lado consumidor de {@code identidad-notificaciones-cuenta-restringida.json}. */
class ConsumidorDeCuentasRestringidasTest {

    private final List<String> anotadas = new ArrayList<>();
    private final ConsumidorDeCuentasRestringidasKafka consumidor =
            new ConsumidorDeCuentasRestringidasKafka(new AnotarCuentaRestringida(null, null) {
                @Override
                public boolean anotar(UUID usuarioId, AccesoDeLaCuenta acceso, Instant desde, ContextoSesion ctx) {
                    return anotadas.add(usuarioId + " " + acceso + " " + desde);
                }
            });

    private static JsonNode pacto() throws Exception {
        return new ObjectMapper()
                .readTree(Files.readString(Path.of("")
                        .toAbsolutePath()
                        .resolve("../../contratos/pactos/identidad-notificaciones-cuenta-restringida.json")
                        .normalize()));
    }

    private void llega(String topico, String cuerpo) {
        var registro = new ConsumerRecord<>(topico, 0, 0L, UUID.randomUUID().toString(), cuerpo);
        for (String cabecera : List.of("event_id", "correlation_id")) {
            registro.headers().add(cabecera, UUID.randomUUID().toString().getBytes(StandardCharsets.UTF_8));
        }
        consumidor.alCambiar(registro);
    }

    @Test
    @DisplayName("pacto · consumidor: lee el ejemplo publicado")
    void pactoVigente() throws Exception {
        JsonNode ejemplo = pacto().path("ejemplo");
        llega(pacto().path("topico").asText(), ejemplo.toString());
        assertThat(anotadas)
                .containsExactly(ejemplo.path("usuarioId").asText() + " NINGUNO "
                        + ejemplo.path("desde").asText());
    }

    @ParameterizedTest(name = "{0} = {1}")
    @CsvSource({"acceso, quizas", "desde, ayer", "usuarioId, nadie"})
    @DisplayName("invalido: un campo ilegible no se adivina, va a la cola de fallos")
    void ilegible(String campo, String valor) throws Exception {
        ObjectNode cuerpo = pacto().path("ejemplo").deepCopy();
        cuerpo.put(campo, valor);
        assertThatThrownBy(() -> llega("aportaya.identidad.cuenta_restringida", cuerpo.toString()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(anotadas).isEmpty();
    }
}
