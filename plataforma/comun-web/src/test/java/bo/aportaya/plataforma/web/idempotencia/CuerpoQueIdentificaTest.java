package bo.aportaya.plataforma.web.idempotencia;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class CuerpoQueIdentificaTest {

    private final CuerpoQueIdentifica cuerpo = new CuerpoQueIdentifica(Set.of("evidenciaMfa"));

    private String de(String json) {
        return new String(cuerpo.de(json.getBytes(StandardCharsets.UTF_8)), StandardCharsets.UTF_8);
    }

    @Test
    @DisplayName("reintento con otra evidencia, sin ella o con otros espacios: el mismo pedido")
    void mismaOperacion() {
        String una = de("{\"producto\":\"a\",\"monto\":\"120.00\",\"evidenciaMfa\":\"uno\"}");
        assertThat(de("{\"producto\":\"a\",\"monto\":\"120.00\",\"evidenciaMfa\":\"dos\"}"))
                .isEqualTo(una);
        assertThat(de("{ \"producto\": \"a\", \"monto\": \"120.00\" }")).isEqualTo(una);
        assertThat(una).doesNotContain("evidenciaMfa");
    }

    @Test
    @DisplayName("rechaza confundir pedidos: cambian un valor, un numero, un campo de mas o la evidencia de otro nivel")
    void otraOperacion() {
        String una = de("{\"monto\":1.10}");
        assertThat(de("{\"monto\":1.1}")).isNotEqualTo(una);
        assertThat(de("{\"monto\":1.10,\"nota\":null}")).isNotEqualTo(una);
        assertThat(de("{\"monto\":1.10,\"otro\":{\"evidenciaMfa\":\"x\"}}"))
                .isNotEqualTo(de("{\"monto\":1.10,\"otro\":{\"evidenciaMfa\":\"y\"}}"));
    }

    @Test
    @DisplayName("limite: vacio, ilegible, una lista o sin campos declarados quedan como llegaron")
    void sinTocar() {
        for (String crudo : new String[] {"", "{roto", "[1, 2]", "\"evidenciaMfa\""}) {
            assertThat(de(crudo)).isEqualTo(crudo);
        }
        byte[] conEspacios = "{ \"evidenciaMfa\": \"x\" }".getBytes(StandardCharsets.UTF_8);
        assertThat(new CuerpoQueIdentifica(Set.of()).de(conEspacios)).isEqualTo(conEspacios);
    }
}
