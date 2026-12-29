package bo.aportaya.cumplimiento.cribados;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.cumplimiento.cribados.dominio.Cotejo;
import bo.aportaya.cumplimiento.cribados.dominio.NombreNormalizado;
import bo.aportaya.cumplimiento.cribados.infraestructura.FuenteDeListasDoble;
import bo.aportaya.plataforma.dominio.DocumentoNormalizado;
import java.time.LocalDate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Condicion 125 · la fuerza de una coincidencia, contra el doble declarado de la lista. Todos los nombres son SINTETICOS. */
class CotejoFuerzaTest {

    private static final double UMBRAL = 0.9;

    @ParameterizedTest(name = "{0} · {1} · {2} → {3}")
    @DisplayName(
            "la fuerza sale del documento, el nombre y la fecha de nacimiento; ninguna coincidencia se descarta sola")
    @CsvSource({
        "Otra Persona Distinta,      1234567 LP,  ,           FUERTE",
        "Persona Sintetica Listada,  1234567 SC,  ,           FUERTE",
        "Persona Sintetica Listada,  ,            1990-02-03, FUERTE",
        "Listada Sintetica Persona,  7654321,     1990-02-03, FUERTE",
        "Otra Persona Distinta,      1234567 SC,  ,           A_REVISAR",
        "Otra Persona Distinta,      1234567,     1990-02-03, A_REVISAR",
        "Persona Sintetica Listada,  7654321 LP,  1991-02-03, A_REVISAR",
        "Persona Sintetica Listada,  ,            ,           A_REVISAR",
        "Otra Persona Distinta,      7654321 LP,  1990-02-03, NINGUNA"
    })
    void fuerza(String nombre, String documento, LocalDate nacimiento, Cotejo.Fuerza esperada) {
        var lista = new FuenteDeListasDoble(true, "DOBLE", "Persona Sintetica Listada|1234567 LP|1990-02-03", "")
                .vigentes();
        var veredicto = Cotejo.cotejar(
                NombreNormalizado.de(nombre), DocumentoNormalizado.de(documento), nacimiento, lista, UMBRAL);
        assertThat(veredicto.fuerza()).isEqualTo(esperada);
        assertThat(veredicto.coincidencias()).isEqualTo(esperada == Cotejo.Fuerza.NINGUNA ? 0 : 1);
    }

    @Test
    @DisplayName("con varias coincidencias manda la mas fuerte, tambien al sumar a dos partes")
    void laMasFuerte() {
        var lista = new FuenteDeListasDoble(
                        true, "DOBLE", "Persona Sintetica Listada|;Persona Sintetica Listada|1234567 LP", "")
                .vigentes();
        var fuerte = Cotejo.cotejar(
                NombreNormalizado.de("Persona Sintetica Listada"),
                DocumentoNormalizado.de("1234567"),
                null,
                lista,
                UMBRAL);
        assertThat(fuerte.coincidencias()).isEqualTo(2);
        assertThat(fuerte.fuerza()).isEqualTo(Cotejo.Fuerza.FUERTE);
        var limpia = Cotejo.cotejar(
                NombreNormalizado.de("Panaderia Sintetica del Sur SRL"), null, lista, UMBRAL);
        assertThat(limpia.sumar(fuerte).fuerza()).isEqualTo(Cotejo.Fuerza.FUERTE);
    }
}
