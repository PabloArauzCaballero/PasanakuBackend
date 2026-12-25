package bo.aportaya.identidad.dominio;

import static org.assertj.core.api.Assertions.assertThat;

import java.security.SecureRandom;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class CodigoDeRespaldoTest {

    @Test
    @DisplayName("correcto: el codigo nuevo tiene 24 simbolos en grupos de cuatro y se normaliza a si mismo")
    void nuevo() {
        String codigo = CodigoDeRespaldo.nuevo(new SecureRandom());
        assertThat(codigo).matches("([0-9A-HJKMNP-TV-Z]{4}-){5}[0-9A-HJKMNP-TV-Z]{4}");
        assertThat(CodigoDeRespaldo.normalizar(codigo)).contains(codigo.replace("-", ""));
    }

    @Test
    @DisplayName("limite: minusculas, espacios y las letras que se confunden (O, I, L) se leen igual")
    void tolerante() {
        assertThat(CodigoDeRespaldo.normalizar(" o0il aaaa bbbb cccc dddd eeee "))
                .contains("0011AAAABBBBCCCCDDDDEEEE");
    }

    @Test
    @DisplayName("invalido: un TOTP, un largo distinto o un simbolo ajeno no son un codigo de respaldo")
    void invalidos() {
        for (String malo : new String[] {null, "", "123456", "A".repeat(23), "A".repeat(25), "U".repeat(24)}) {
            assertThat(CodigoDeRespaldo.normalizar(malo)).isEmpty();
        }
    }
}
