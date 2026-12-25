package bo.aportaya.erp.consumo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.Moneda;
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

/** El pacto {@code publicidad-erp-factura-generada.json} del lado de erp. */
class ConsumidorDeFacturasDePublicidadKafkaTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final UUID EVENTO = UUID.randomUUID();

    private static ObjectNode ejemplo() throws IOException {
        Path raiz = Path.of("").toAbsolutePath();
        while (raiz != null && !Files.isDirectory(raiz.resolve("contratos/pactos"))) {
            raiz = raiz.getParent();
        }
        return (ObjectNode)
                JSON.readTree(Files.readString(raiz.resolve("contratos/pactos/publicidad-erp-factura-generada.json")))
                        .get("ejemplo");
    }

    private static ConsumerRecord<String, String> registro(String cuerpo) {
        var r = new ConsumerRecord<String, String>("topico", 0, 0L, "clave", cuerpo);
        r.headers().add("event_id", EVENTO.toString().getBytes(StandardCharsets.UTF_8));
        return r;
    }

    @Test
    @DisplayName("Correcto: el ejemplo del pacto se lee con el importe exacto y su moneda")
    void pacto() throws IOException {
        var factura =
                ConsumidorDeFacturasDePublicidadKafka.leer(registro(ejemplo().toString()));
        assertThat(factura.eventoId()).isEqualTo(EVENTO);
        assertThat(factura.monto()).isEqualByComparingTo("125.50");
        assertThat(factura.moneda()).isEqualTo(Moneda.BOB);
        assertThat(factura.conCuentaPorCobrar()).isFalse();
    }

    @ParameterizedTest(name = "{0} = «{1}» se rechaza")
    @DisplayName("Invalido: un importe o una moneda que no se entienden no se adivinan")
    @CsvSource({
        "montoTotal, 0.00",
        "montoTotal, -1.00",
        "montoTotal, 1.234",
        "montoTotal, mil",
        "moneda, XXX",
        "moneda, ' '",
        "facturaPublicidadId, x",
        "conCuentaPorCobrar, false"
    })
    void invalido(String campo, String valor) throws IOException {
        var malo = ejemplo().put(campo, valor).toString();
        assertThatThrownBy(() -> ConsumidorDeFacturasDePublicidadKafka.leer(registro(malo)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("Invalido: un evento anterior, sin moneda, se rechaza en vez de suponerla")
    void sinMoneda() throws IOException {
        var viejo = ejemplo();
        viejo.remove("moneda");
        assertThatThrownBy(() -> ConsumidorDeFacturasDePublicidadKafka.leer(registro(viejo.toString())))
                .hasMessageContaining("moneda");
    }
}
