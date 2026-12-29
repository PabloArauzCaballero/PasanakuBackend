package bo.aportaya.cumplimiento.cribados;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.cumplimiento.cribados.dominio.Cotejo;
import bo.aportaya.cumplimiento.cribados.dominio.NombreNormalizado;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-143 · cuando dos documentos escritos distinto son el mismo. Datos SINTETICOS. */
class CotejoDeDocumentosTest {

    private static final double UMBRAL = 0.9;

    @Test
    @DisplayName("limite: el documento de una persona coincide aunque cambien guiones, mayusculas o el complemento")
    void mismoDocumentoDeUnaPersona() {
        assertThat(contra("AB1234567", "ab-1234567")).isEqualTo(1);
        assertThat(contra("1234567", "1234567-1A")).isEqualTo(1);
        assertThat(contra("1234567-1A", "1234567")).isEqualTo(1);
        assertThat(contra("1234567", "1234567LP")).isEqualTo(1);
        assertThat(contra("1234567", "12345671A")).as("complemento sin guion").isEqualTo(1);
        assertThat(contra("1234567", "123456789A")).as("otro numero con letra").isZero();
        assertThat(contra("XZ9871", "xz-9871")).as("menos de cinco digitos").isEqualTo(1);
        assertThat(contra("AB1234567", "CD1234567")).as("otro pasaporte").isZero();
        assertThat(contra("1234567-1A", "1234567-2B"))
                .as("mismo numero con otro complemento: lo revisa una persona")
                .isEqualTo(1);
        assertThat(contra("1234567", "12345678")).as("otro numero").isZero();
        assertThat(contra("---", "-")).as("sin documento no hay coincidencia").isZero();
        assertThat(contra("1234567", null)).isZero();
    }

    /** Coincidencias de alguien con ese documento contra una lista que tiene otro nombre y este documento. */
    private static int contra(String enLaLista, String documento) {
        var lista = new Cotejo.Instantanea(
                List.of(new Cotejo.Registro(NombreNormalizado.de("Persona Inventada en Lista"), enLaLista)),
                "V1",
                false);
        return Cotejo.cotejar(NombreNormalizado.de("Otra Distinta"), documento, lista, UMBRAL)
                .coincidencias();
    }

    @Test
    @DisplayName("negocios: el NIT se compara con la misma normalizacion")
    void nitConSignos() {
        assertThat(contra("9990001", "999-0001")).isEqualTo(1);
    }
}
