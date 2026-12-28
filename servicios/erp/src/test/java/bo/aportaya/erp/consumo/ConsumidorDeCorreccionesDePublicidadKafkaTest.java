package bo.aportaya.erp.consumo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.Moneda;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** El pacto {@code publicidad-erp-factura-corregida.json} del lado de erp. */
class ConsumidorDeCorreccionesDePublicidadKafkaTest {

    private static ObjectNode ejemplo() throws IOException {
        Path raiz = Path.of("").toAbsolutePath();
        while (raiz != null && !Files.isDirectory(raiz.resolve("contratos/pactos"))) {
            raiz = raiz.getParent();
        }
        return (ObjectNode) new ObjectMapper()
                .readTree(Files.readString(raiz.resolve("contratos/pactos/publicidad-erp-factura-corregida.json")))
                .get("ejemplo");
    }

    private static ConsumerRecord<String, String> registro(ObjectNode cuerpo) {
        return new ConsumerRecord<>("topico", 0, 0L, "clave", cuerpo.toString());
    }

    @Test
    @DisplayName("Correcto: el ejemplo del pacto se lee con su ajuste, su factura, el importe exacto y su moneda")
    void pacto() throws IOException {
        var correccion = ConsumidorDeCorreccionesDePublicidadKafka.leer(registro(ejemplo()));
        assertThat(correccion.ajusteId()).hasToString("e8000000-0000-4000-8000-0000000000a1");
        assertThat(correccion.facturaId()).hasToString("e8000000-0000-4000-8000-0000000000f1");
        assertThat(correccion.monto()).isEqualByComparingTo("125.50");
        assertThat(correccion.moneda()).isEqualTo(Moneda.BOB);
    }

    @ParameterizedTest(name = "{0} = «{1}» se rechaza")
    @DisplayName("Invalido: una correccion que no se entiende no se adivina")
    @CsvSource({"monto, 0.00", "monto, 1.234", "moneda, XXX", "ajusteId, x", "facturaPublicidadId, ' '"})
    void invalido(String campo, String valor) throws IOException {
        var malo = ejemplo().put(campo, valor);
        assertThatThrownBy(() -> ConsumidorDeCorreccionesDePublicidadKafka.leer(registro(malo)))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
