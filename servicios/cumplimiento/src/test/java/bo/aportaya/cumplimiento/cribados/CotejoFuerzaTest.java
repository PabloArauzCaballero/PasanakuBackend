package bo.aportaya.cumplimiento.cribados;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.cumplimiento.cribados.dominio.Cotejo;
import bo.aportaya.cumplimiento.cribados.dominio.CriteriosDeCotejo;
import bo.aportaya.cumplimiento.cribados.dominio.NombreNormalizado;
import bo.aportaya.cumplimiento.cribados.infraestructura.FuenteDeListasDoble;
import bo.aportaya.plataforma.dominio.DocumentoNormalizado;
import java.time.LocalDate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * Condicion 125 · la fuerza sale de las reglas configuradas. Las de aca son SINTETICAS y sin sentido de negocio: prueban el
 * mecanismo, no dicen que decide Cumplimiento. Todos los nombres son inventados.
 */
class CotejoFuerzaTest {

    private static final CriteriosDeCotejo REGLAS = CriteriosDeCotejo.leer(
                    "0.85", "FECHA", "DOCUMENTO;NOMBRE+NUMERO", "srl", "1")
            .orElseThrow();

    @ParameterizedTest(name = "{0} · {1} · {2} → {3}")
    @DisplayName("cada senal que coincide cuenta solo lo que las reglas configuradas digan")
    @CsvSource({
        "Otra Persona Distinta,      7654321 LP,  1990-02-03, FUERTE",
        "Otra Persona Distinta,      1234567 LP,  ,           A_REVISAR",
        "Persona Sintetica Listada,  1234567 SC,  ,           A_REVISAR",
        "Persona Sintetica Listada,  ,            ,           NINGUNA",
        "Otra Persona Distinta,      1234567 SC,  ,           NINGUNA"
    })
    void fuerza(String nombre, String documento, LocalDate nacimiento, Cotejo.Fuerza esperada) {
        var lista = new FuenteDeListasDoble(true, "DOBLE", "Persona Sintetica Listada|1234567 LP|1990-02-03", "")
                .vigentes();
        var veredicto = Cotejo.cotejar(
                NombreNormalizado.de(nombre), DocumentoNormalizado.de(documento), nacimiento, lista, REGLAS);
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
                CriteriosSinteticos.VALORES);
        assertThat(fuerte.coincidencias()).isEqualTo(2);
        assertThat(fuerte.fuerza()).isEqualTo(Cotejo.Fuerza.FUERTE);
        var limpia = Cotejo.cotejar(
                NombreNormalizado.de("Panaderia Sintetica del Sur SRL"), null, lista, CriteriosSinteticos.VALORES);
        assertThat(limpia.sumar(fuerte).fuerza()).isEqualTo(Cotejo.Fuerza.FUERTE);
    }
}
