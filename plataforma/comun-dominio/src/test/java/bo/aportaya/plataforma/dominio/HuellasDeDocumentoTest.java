package bo.aportaya.plataforma.dominio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Condicion 125 · las huellas dicen lo mismo que comparar los documentos, sin tener el numero. Datos SINTETICOS. */
class HuellasDeDocumentoTest {

    private static final HuellasDeDocumento HUELLAS = new HuellasDeDocumento("clave-sintetica-de-treinta-y-dos-o-mas");

    @ParameterizedTest
    @CsvSource({
        "1234567 LP, 1.234.567-LP",
        "1234567 LP, 1234567 SC",
        "1234567 LP, 1234567",
        "1234567-1A LP, 1234567 LP",
        "1234567-1A LP, 12345671ALP",
        "1234567 LP, 1234568 LP",
        "AB1234567, ab-1234567",
        "0012345 LP, 12345 LP"
    })
    @DisplayName("correcto y limite: comparar huellas da lo mismo que comparar los documentos")
    void comoElDocumento(String uno, String otro) {
        var a = DocumentoNormalizado.de(uno);
        var b = DocumentoNormalizado.de(otro);
        assertThat(HUELLAS.de(a).orElseThrow().comparar(HUELLAS.de(b).orElseThrow()))
                .isEqualTo(a.comparar(b));
    }

    @Test
    @DisplayName("la huella no muestra el numero, y con otra clave no coincide")
    void conOtraClave() {
        var documento = DocumentoNormalizado.de("1234567 LP");
        var huella = HUELLAS.de(documento).orElseThrow();
        assertThat(huella.numero() + huella.completa() + huella.claveId()).doesNotContain("1234567");
        assertThat(huella.toString()).doesNotContain(huella.numero());
        var otras = new HuellasDeDocumento("otra-clave-sintetica-de-treinta-y-dos");
        assertThat(otras.claveId()).isNotEqualTo(HUELLAS.claveId());
        assertThat(otras.de(documento).orElseThrow().comparar(huella))
                .isEqualTo(DocumentoNormalizado.Comparacion.DISTINTO);
    }

    @Test
    @DisplayName("invalido: sin clave no hay huellas; con una corta no se construye; sin numero no hay huella")
    void sinClave() {
        assertThat(new HuellasDeDocumento("").disponibles()).isFalse();
        assertThat(new HuellasDeDocumento(null).de(DocumentoNormalizado.de("1234567")))
                .isEmpty();
        assertThatThrownBy(() -> new HuellasDeDocumento("corta")).isInstanceOf(IllegalArgumentException.class);
        assertThat(HUELLAS.de(DocumentoNormalizado.de(" - "))).isEmpty();
    }
}
