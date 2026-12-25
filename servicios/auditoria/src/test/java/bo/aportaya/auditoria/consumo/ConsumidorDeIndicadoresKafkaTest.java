package bo.aportaya.auditoria.consumo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.auditoria.aplicacion.RegistroDeIndicadores.Detras;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ConsumidorDeIndicadoresKafkaTest {

    private static ConsumerRecord<String, String> registro(String cuerpo) {
        var r = new ConsumerRecord<>("aportaya.nucleo_financiero.indicador_calculado", 0, 0L, "clave", cuerpo);
        r.headers().add("event_id", UUID.randomUUID().toString().getBytes(StandardCharsets.UTF_8));
        r.headers().add("correlation_id", UUID.randomUUID().toString().getBytes(StandardCharsets.UTF_8));
        r.headers().add("occurred_at", "2026-12-01T06:15:00Z".getBytes(StandardCharsets.UTF_8));
        return r;
    }

    private static final String BUENO =
            """
            {"codigo":"SALDO_CARGADO","nombre":"Saldo cargado","valor":"1500.00","unidad":"BOB",\
            "periodo":"2026-09","casos":6,"provisorio":false,"dimension":"GLOBAL"}""";

    @Test
    @DisplayName("correcto: lee código, valor exacto, unidad, período y casos")
    void correcto() {
        var e = ConsumidorDeIndicadoresKafka.leer(registro(BUENO));

        assertThat(e.codigo()).isEqualTo("SALDO_CARGADO");
        assertThat(e.valor()).isEqualByComparingTo("1500.00");
        assertThat(e.periodo()).isEqualTo("2026-09");
        assertThat(e.casos()).isEqualTo(6);
        assertThat(e.provisorio()).isFalse();
        assertThat(e.calculadoEn()).isEqualTo("2026-12-01T06:15:00Z");
    }

    @Test
    @DisplayName("límite: sin provisorio se lee como definitivo")
    void sinProvisorio() {
        assertThat(ConsumidorDeIndicadoresKafka.leer(registro(BUENO.replace(",\"provisorio\":false", "")))
                        .provisorio())
                .isFalse();
    }

    @Test
    @DisplayName("inválido: período mal formado, sin casos o valor no numérico se rechazan")
    void rechazos() {
        assertThatThrownBy(() -> ConsumidorDeIndicadoresKafka.leer(registro(BUENO.replace("2026-09", "09/2026"))))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ConsumidorDeIndicadoresKafka.leer(registro(BUENO.replace("\"casos\":6,", ""))))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ConsumidorDeIndicadoresKafka.leer(registro(BUENO.replace("\"1500.00\"", "\"mucho\""))))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("límite: un servicio que todavía no cuenta personas se lee, y queda dicho que no las contó")
    void sinPersonas() {
        assertThat(ConsumidorDeIndicadoresKafka.leer(registro(BUENO)).detras()).isEqualTo(Detras.SIN_CONTAR);
    }

    @Test
    @DisplayName("inválido: personas sin sus partes, o que no son un número, se rechazan")
    void personasMalFormadas() {
        for (String mal : List.of(
                "\"personas\":6}",
                "\"personas\":\"seis\",\"partesOcultas\":[],\"personasEnPartesOcultas\":0}",
                "\"personas\":6,\"partesOcultas\":\"2026-09-03\",\"personasEnPartesOcultas\":5}")) {
            assertThatThrownBy(() -> ConsumidorDeIndicadoresKafka.leer(registro(BUENO.replace("}", "," + mal))))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Test
    @DisplayName("pacto con los servicios · consumidor: lee el ejemplo del pacto y todo lo que exige viene en él")
    void pactoConLosServicios() throws IOException {
        JsonNode pacto = pacto();
        JsonNode ejemplo = pacto.path("ejemplo");

        var e = ConsumidorDeIndicadoresKafka.leer(registro(ejemplo.toString()));

        assertThat(e.codigo()).isEqualTo(ejemplo.path("codigo").asText());
        assertThat(e.valor()).isEqualByComparingTo(ejemplo.path("valor").asText());
        assertThat(e.unidad()).isEqualTo(ejemplo.path("unidad").asText());
        assertThat(e.casos()).isEqualTo(ejemplo.path("casos").asLong());
        assertThat(e.detras()).isEqualTo(new Detras(6L, Set.of("2026-09-03"), 5, false, false));
        for (JsonNode campo : pacto.path("consumidorExige")) {
            assertThat(ejemplo.has(campo.asText())).as(campo.asText()).isTrue();
        }
    }

    @Test
    @DisplayName("pacto del hueco: lee el ejemplo, y rechaza un motivo desconocido o un período mal formado")
    void sinValor() throws IOException {
        String ejemplo = pacto("servicios-auditoria-indicador-sin-valor.json")
                .path("ejemplo")
                .toString();

        var e = ConsumidorDeIndicadoresKafka.leerSinValor(registro(ejemplo));

        assertThat(e.hueco().codigo()).isEqualTo("SALDO_CARGADO");
        assertThat(e.hueco().periodo()).isEqualTo("2026-10-15");
        assertThat(e.hueco().motivo()).isEqualTo("SIN_DATOS");
        assertThat(e.hueco().unidad()).isEqualTo("BOB");
        assertThat(e.hueco().reconstruible()).isTrue();
        assertThatThrownBy(() ->
                        ConsumidorDeIndicadoresKafka.leerSinValor(registro(ejemplo.replace("SIN_DATOS", "PORQUE_SI"))))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ConsumidorDeIndicadoresKafka.leerSinValor(
                        registro(ejemplo.replace("2026-10-15", "15/10/2026"))))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private static JsonNode pacto() throws IOException {
        return pacto("servicios-auditoria-indicador-calculado.json");
    }

    private static JsonNode pacto(String nombre) throws IOException {
        Path raiz = Path.of("").toAbsolutePath();
        String archivo = "contratos/pactos/" + nombre;
        while (raiz != null && !Files.isRegularFile(raiz.resolve(archivo))) {
            raiz = raiz.getParent();
        }
        return new ObjectMapper().readTree(Files.readString(raiz.resolve(archivo), StandardCharsets.UTF_8));
    }
}
