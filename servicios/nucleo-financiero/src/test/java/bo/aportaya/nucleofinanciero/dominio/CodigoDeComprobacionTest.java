package bo.aportaya.nucleofinanciero.dominio;

import static org.assertj.core.api.Assertions.assertThat;

import java.security.SecureRandom;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-15 · El codigo que se imprime y se vuelve a teclear. */
class CodigoDeComprobacionTest {

    @Test
    @DisplayName("lo impreso se lee igual aunque se copie en minusculas, sin guiones o confundiendo la O con el cero")
    void leeLoQueImprime() {
        var azar = new SecureRandom();
        for (int i = 0; i < 200; i++) {
            var codigo = CodigoDeComprobacion.nuevo(azar);
            assertThat(codigo.impreso()).matches("([0-9A-HJKMNP-TV-Z]{5}-){3}[0-9A-HJKMNP-TV-Z]{5}");
            String copiado = codigo.impreso()
                    .toLowerCase(java.util.Locale.ROOT)
                    .replace("-", " ")
                    .replace('0', 'o')
                    .replace('1', 'l');
            assertThat(CodigoDeComprobacion.leido(copiado)).hasValue(codigo);
        }
    }

    @Test
    @DisplayName("lo pegado desde un PDF o un chat, con guion largo, signo menos o espacio duro, es el mismo codigo")
    void pegado() {
        var codigo = CodigoDeComprobacion.nuevo(new SecureRandom());
        for (String raya : new String[] {"\u2013", "\u2014", "\u2010", "\u2212", "\u00A0", "\u00AD", " - "}) {
            assertThat(CodigoDeComprobacion.leido(codigo.impreso().replace("-", raya)))
                    .hasValue(codigo);
        }
        assertThat(CodigoDeComprobacion.leido(codigo.impreso().replace("-", "_")))
                .isEmpty();
    }

    @Test
    @DisplayName("rechaza uno mas corto, mas largo o con signos ajenos")
    void rechaza() {
        assertThat(CodigoDeComprobacion.leido("0".repeat(19))).isEmpty();
        assertThat(CodigoDeComprobacion.leido("0".repeat(21))).isEmpty();
        assertThat(CodigoDeComprobacion.leido("0".repeat(19) + "U")).isEmpty();
        assertThat(CodigoDeComprobacion.leido("0".repeat(19) + "%")).isEmpty();
        assertThat(CodigoDeComprobacion.leido("0".repeat(20))).isPresent();
    }

    @Test
    @DisplayName("ni su texto ni su huella dejan ver el codigo")
    void noSeFiltra() {
        var codigo = CodigoDeComprobacion.nuevo(new SecureRandom());
        assertThat(codigo.toString()).doesNotContain(codigo.valor());
        assertThat(codigo.huella()).hasSize(64).doesNotContainIgnoringCase(codigo.valor());
    }
}
