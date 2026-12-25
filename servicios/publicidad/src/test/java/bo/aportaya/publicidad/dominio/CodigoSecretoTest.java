package bo.aportaya.publicidad.dominio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.HashSet;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class CodigoSecretoTest {

    private static final UUID COMPRA = UUID.fromString("c0000000-0000-4000-8000-000000000001");
    private static final UUID OTRA = UUID.fromString("c0000000-0000-4000-8000-000000000002");
    private final CodigoSecreto secreto = new CodigoSecreto("x".repeat(32));

    @Test
    @DisplayName("ocho digitos siempre, sin repetirse de forma visible")
    void nuevos() {
        var vistos = new HashSet<String>();
        for (int i = 0; i < 1000; i++) {
            String c = CodigoSecreto.nuevo();
            assertThat(c).matches("\\d{8}");
            vistos.add(c);
        }
        assertThat(vistos).hasSizeGreaterThan(990);
    }

    @Test
    @DisplayName("la huella depende de la compra y del secreto, y no contiene el codigo")
    void huella() {
        String h = secreto.huella(COMPRA, "12345678");
        assertThat(h).matches("[0-9a-f]{64}").doesNotContain("12345678");
        assertThat(secreto.coincide(h, COMPRA, "12345678")).isTrue();
        assertThat(secreto.coincide(h, COMPRA, "12345679")).isFalse();
        assertThat(secreto.coincide(h, OTRA, "12345678")).isFalse();
        assertThat(new CodigoSecreto("y".repeat(32)).coincide(h, COMPRA, "12345678"))
                .isFalse();
    }

    @Test
    @DisplayName("lee digitos con espacios y el QR de esta compra; lo demas no es un codigo")
    void leer() {
        assertThat(CodigoSecreto.leer(" 1234 5678 ", COMPRA)).contains("12345678");
        assertThat(CodigoSecreto.leer(CodigoSecreto.contenidoQr(COMPRA, "12345678"), COMPRA))
                .contains("12345678");
        assertThat(CodigoSecreto.leer(CodigoSecreto.contenidoQr(OTRA, "12345678"), COMPRA))
                .isEmpty();
        for (String malo :
                new String[] {null, "", "1234567", "123456789", "1234567a", "APORTAYA:ENTREGA:1:x:12345678"}) {
            assertThat(CodigoSecreto.leer(malo, COMPRA)).as("%s", malo).isEmpty();
        }
    }

    @Test
    @DisplayName("invalido: un secreto corto no arranca")
    void secretoCorto() {
        assertThatThrownBy(() -> new CodigoSecreto("corto")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new CodigoSecreto(null)).isInstanceOf(IllegalArgumentException.class);
    }
}
