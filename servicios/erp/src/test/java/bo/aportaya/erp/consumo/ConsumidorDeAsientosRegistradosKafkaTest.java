package bo.aportaya.erp.consumo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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

/** El pacto {@code nucleo-financiero-erp-asiento-registrado.json} del lado de erp. */
class ConsumidorDeAsientosRegistradosKafkaTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final UUID EVENTO = UUID.randomUUID();
    private static final UUID ASIENTO = UUID.randomUUID();

    private static ObjectNode pacto(String archivo) throws IOException {
        Path raiz = Path.of("").toAbsolutePath();
        while (raiz != null && !Files.isDirectory(raiz.resolve("contratos/pactos"))) {
            raiz = raiz.getParent();
        }
        return (ObjectNode)
                JSON.readTree(Files.readString(raiz.resolve("contratos/pactos").resolve(archivo)));
    }

    private static ObjectNode ejemplo() throws IOException {
        return (ObjectNode)
                pacto("nucleo-financiero-erp-asiento-registrado.json").get("ejemplo");
    }

    private static ConsumerRecord<String, String> registro(String clave, String cuerpo) {
        var r = new ConsumerRecord<String, String>("topico", 0, 0L, clave, cuerpo);
        r.headers().add("event_id", EVENTO.toString().getBytes(StandardCharsets.UTF_8));
        return r;
    }

    @Test
    @DisplayName("Correcto: el ejemplo del pacto da el asiento, su documento y el hecho")
    void correcto() throws IOException {
        var aviso = ConsumidorDeAsientosRegistradosKafka.leer(
                registro(ASIENTO.toString(), ejemplo().toString()));
        assertThat(aviso.eventoId()).isEqualTo(EVENTO);
        assertThat(aviso.asientoId()).isEqualTo(ASIENTO);
        assertThat(aviso.origenTipo()).isEqualTo("FACTURA_PROVEEDOR");
        assertThat(aviso.hecho()).isEqualTo("FACTURA_APROBADA");
    }

    @Test
    @DisplayName("Limite: el asiento de otro servicio se lee aunque no diga el hecho, y no va a la cola muerta")
    void deOtroServicio() throws IOException {
        var ajeno = ejemplo().put("origenTipo", "BILLETERA");
        ajeno.remove("hecho");
        assertThat(ConsumidorDeAsientosRegistradosKafka.leer(registro(ASIENTO.toString(), ajeno.toString()))
                        .origenTipo())
                .isEqualTo("BILLETERA");
    }

    @ParameterizedTest(name = "sin {0} se rechaza")
    @DisplayName("Invalido: un asiento del ERP al que le falta un dato no se saltea")
    @ValueSource(strings = {"origenTipo", "origenId", "hecho"})
    void invalido(String campo) throws IOException {
        var malo = ejemplo();
        malo.remove(campo);
        assertThatThrownBy(
                        () -> ConsumidorDeAsientosRegistradosKafka.leer(registro(ASIENTO.toString(), malo.toString())))
                .hasMessageContaining(campo);
    }

    @Test
    @DisplayName("Invalido: sin el id del asiento, o con uno que no es un id")
    void sinAsiento() throws IOException {
        String cuerpo = ejemplo().toString();
        assertThatThrownBy(() -> ConsumidorDeAsientosRegistradosKafka.leer(registro(null, cuerpo)))
                .hasMessageContaining("id del asiento");
        assertThatThrownBy(() -> ConsumidorDeAsientosRegistradosKafka.leer(registro("x", cuerpo)))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
