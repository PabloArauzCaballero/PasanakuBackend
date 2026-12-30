package bo.aportaya.cumplimiento.cribados;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.cumplimiento.cribados.dominio.Cotejo.Coincidente;
import bo.aportaya.cumplimiento.cribados.dominio.Cotejo.Fuerza;
import bo.aportaya.cumplimiento.cribados.dominio.Cotejo.Registro;
import bo.aportaya.cumplimiento.cribados.dominio.HuellaDeCoincidencias;
import bo.aportaya.cumplimiento.cribados.dominio.NombreNormalizado;
import bo.aportaya.plataforma.dominio.DocumentoNormalizado.Comparacion;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** R-UIF-27 · la huella cambia si cambia cualquier cosa que se comparo, y no depende del orden de la lista. SINTETICO. */
class HuellaDeCoincidenciasTest {

    private static final String CLAVE = "clave-sintetica-de-treinta-y-dos-o-mas";
    private static final NombreNormalizado NOMBRE = NombreNormalizado.de("Persona Sintetica");
    private static final Coincidente UNO =
            coincide("Persona Sintetica", "1234567 LP", Comparacion.IGUAL, Fuerza.A_REVISAR);
    private static final Coincidente OTRO =
            coincide("Persona Sintetica", "7654321 SC", Comparacion.DISTINTO, Fuerza.FUERTE);

    private static Coincidente coincide(String nombre, String documento, Comparacion comparacion, Fuerza fuerza) {
        return new Coincidente(new Registro(NombreNormalizado.de(nombre), documento), comparacion, fuerza);
    }

    private static String huella(String clave, Coincidente... encontrados) {
        return new HuellaDeCoincidencias(clave)
                .de(NOMBRE, null, List.of(encontrados))
                .orElseThrow();
    }

    @Test
    @DisplayName("lo mismo en otro orden da la misma huella, y no contiene lo que se comparo")
    void mismoContenido() {
        assertThat(huella(CLAVE, UNO, OTRO)).isEqualTo(huella(CLAVE, OTRO, UNO)).matches("[0-9a-f]{64}");
    }

    @Test
    @DisplayName("cambia con otro registro, otra extension, otra comparacion, otra fecha u otra clave")
    void cambia() {
        var base = huella(CLAVE, UNO);
        assertThat(List.of(
                        huella(CLAVE, UNO, OTRO),
                        huella(CLAVE, coincide("Persona Sintetica", "1234567 SC", Comparacion.IGUAL, Fuerza.A_REVISAR)),
                        huella(
                                CLAVE,
                                coincide(
                                        "Persona Sintetica", "1234567 LP", Comparacion.MISMO_NUMERO, Fuerza.A_REVISAR)),
                        huella("otra-" + CLAVE, UNO),
                        new HuellaDeCoincidencias(CLAVE)
                                .de(NOMBRE, java.time.LocalDate.of(1980, 1, 1), List.of(UNO))
                                .orElseThrow()))
                .doesNotContain(base)
                .doesNotHaveDuplicates();
    }

    @Test
    @DisplayName("sin coincidencias o sin clave no hay huella; una clave corta no arranca")
    void limites() {
        assertThat(new HuellaDeCoincidencias(CLAVE).de(NOMBRE, null, List.of())).isEmpty();
        assertThat(new HuellaDeCoincidencias(" ").de(NOMBRE, null, List.of(UNO)))
                .isEmpty();
        assertThatThrownBy(() -> new HuellaDeCoincidencias("corta")).isInstanceOf(IllegalArgumentException.class);
    }
}
