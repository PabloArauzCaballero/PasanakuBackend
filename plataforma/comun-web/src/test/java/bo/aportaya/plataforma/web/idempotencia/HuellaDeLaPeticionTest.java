package bo.aportaya.plataforma.web.idempotencia;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

class HuellaDeLaPeticionTest {

    private static final byte[] CUERPO = "{\"n\":1}".getBytes(StandardCharsets.UTF_8);

    private static MockHttpServletRequest pedido(String ruta) {
        return new MockHttpServletRequest("POST", ruta);
    }

    @Test
    @DisplayName("sin llave la huella es el SHA-256 del pedido, como hasta ahora")
    void sinLlave() throws Exception {
        String esperada = HexFormat.of()
                .formatHex(MessageDigest.getInstance("SHA-256")
                        .digest("POST /cosas?\n{\"n\":1}".getBytes(StandardCharsets.UTF_8)));
        assertThat(new HuellaDeLaPeticion("").de(pedido("/cosas"), CUERPO)).isEqualTo(esperada);
    }

    @Test
    @DisplayName(
            "con llave la huella depende de la llave, se repite para el mismo pedido y cambia con la ruta o el cuerpo")
    void conLlave() {
        var una = new HuellaDeLaPeticion("llave-sintetica-una");
        String huella = una.de(pedido("/cosas"), CUERPO);
        assertThat(huella).hasSize(64).isEqualTo(una.de(pedido("/cosas"), CUERPO));
        assertThat(huella)
                .isNotEqualTo(new HuellaDeLaPeticion("").de(pedido("/cosas"), CUERPO))
                .isNotEqualTo(new HuellaDeLaPeticion("llave-sintetica-otra").de(pedido("/cosas"), CUERPO))
                .isNotEqualTo(una.de(pedido("/otras"), CUERPO))
                .isNotEqualTo(una.de(pedido("/cosas"), "{\"n\":2}".getBytes(StandardCharsets.UTF_8)));
    }
}
