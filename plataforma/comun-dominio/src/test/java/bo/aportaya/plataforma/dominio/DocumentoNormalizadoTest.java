package bo.aportaya.plataforma.dominio;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.dominio.DocumentoNormalizado.Comparacion;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** La comparacion de documentos, en los tres niveles del contrato. Todos los numeros son SINTETICOS. */
class DocumentoNormalizadoTest {

    @ParameterizedTest(name = "«{0}» y «{1}» → {2}")
    @DisplayName("el mismo documento escrito de otra forma se reconoce; otra extension o complemento queda a revisar")
    @CsvSource({
        "1234567 LP,      1.234.567-lp,   IGUAL",
        "1234567LP,       LP 1234567,     IGUAL",
        "1234567-1A LP,   12345671ALP,    IGUAL",
        "'1234567 1a, LP',1234567-1A-LP,  IGUAL",
        "0001234567 LP,   1234567 LP,     IGUAL",
        "1234567 LP,      1234567 SC,     MISMO_NUMERO",
        "1234567 LP,      1234567,        MISMO_NUMERO",
        "1234567,         1234567,        MISMO_NUMERO",
        "1234567-1A LP,   1234567 LP,     MISMO_NUMERO",
        "1234567-1A LP,   1234567-1B LP,  MISMO_NUMERO",
        "E-1234567,       E 1234567,      MISMO_NUMERO",
        "AB123456,        ab-123456,      MISMO_NUMERO",
        "1234567 LP,      1234568 LP,     DISTINTO",
        "1234567,         12345671,       DISTINTO",
        "1234567,         123456789A,     DISTINTO",
        "AB1234567,       CD1234567,      DISTINTO",
        "XZ9871,          xz-9871,        MISMO_NUMERO",
        "1234567,         12345671A,      MISMO_NUMERO",
        "AB123456,        123456,         DISTINTO"
    })
    void compara(String uno, String otro, Comparacion esperada) {
        var a = DocumentoNormalizado.de(uno);
        var b = DocumentoNormalizado.de(otro);
        assertThat(a.comparar(b)).isEqualTo(esperada);
        assertThat(b.comparar(a)).as("vale en los dos sentidos").isEqualTo(esperada);
    }

    @Test
    @DisplayName("la extension y el complemento pueden venir aparte, y mandan sobre los del texto")
    void aparte() {
        var aparte = DocumentoNormalizado.de("1234567", "lp", "1a");
        assertThat(aparte.comparar(DocumentoNormalizado.de("1234567-1A LP"))).isEqualTo(Comparacion.IGUAL);
        assertThat(DocumentoNormalizado.de("1234567 SC", "LP", null).comparar(DocumentoNormalizado.de("1234567 LP")))
                .isEqualTo(Comparacion.IGUAL);
    }

    @ParameterizedTest(name = "«{0}» con extension {1} y complemento {2}")
    @DisplayName("limite: lo que viene aparte manda aunque el texto diga otra cosa")
    @CsvSource({
        "1234567-1B,      , 1A, ''  , 1A",
        "LP 1234567,    SC,   , SC  , ''",
        "12345671ALP,   SC, 2B, SC  , 2B",
    })
    void lasPartesAparteMandan(String texto, String extension, String complemento, String ext, String comp) {
        var d = DocumentoNormalizado.de(texto, extension, complemento);
        assertThat(d.numero()).isEqualTo("1234567");
        assertThat(d.extension()).isEqualTo(ext);
        assertThat(d.complemento()).isEqualTo(comp);
    }

    @ParameterizedTest
    @DisplayName("invalido: un documento vacio no coincide con nada, ni con otro vacio")
    @CsvSource({"''", "' - . '", "'---'"})
    void vacio(String texto) {
        var d = DocumentoNormalizado.de(texto);
        assertThat(d.estaVacio()).isTrue();
        assertThat(d.comparar(DocumentoNormalizado.de(null))).isEqualTo(Comparacion.DISTINTO);
    }

    @Test
    @DisplayName("el numero no se filtra por toString (regla 90.2.1)")
    void noSeFiltra() {
        assertThat(DocumentoNormalizado.de("1234567 LP").toString()).doesNotContain("1234567", "LP");
    }
}
