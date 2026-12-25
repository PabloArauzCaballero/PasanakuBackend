package bo.aportaya.identidad.dominio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.identidad.PiezasDeOperador;
import bo.aportaya.identidad.dominio.RepartoDeCorreos.Motivo;
import bo.aportaya.identidad.dominio.RepartoDeCorreos.Parte;
import bo.aportaya.identidad.dominio.RepartoDeCorreos.Uso;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class RepartoDeCorreosTest {

    /** 60 + 20 + 40 + 30 + 30, mas 1 de los negocios. En comun: 60 + 30 + 1 = 91. */
    private final RepartoDeCorreos reparto = PiezasDeOperador.reparto(60, 20, 40, 30, 30, 15, 20);

    @ParameterizedTest(name = "{0} con {1} de su parte y {2} en comun: {3}")
    @CsvSource({
        "ALTA, 59, 59, ENTRA",
        "ALTA, 60, 60, PARTE",
        "RECUPERACION, 20, 20, PARTE",
        "INGRESO, 40, 40, PARTE",
        "DINERO, 29, 91, ENTRA",
        "DINERO, 30, 0, PARTE",
        "INGRESO, 39, 91, ENTRA",
        "RECUPERACION, 19, 91, ENTRA",
        "SOCIO, 0, 90, ENTRA",
        "SOCIO, 1, 1, PARTE",
        "ALTA, 10, 91, COMUN",
        "INTERNO, 0, 61, ENTRA",
        "INTERNO, 30, 30, ENTRA",
        "INTERNO, 90, 90, ENTRA",
        "INTERNO, 91, 91, COMUN"
    })
    void porParte(Parte parte, int deLaParte, int enComun, String esperado) {
        assertThat(reparto.rechazo(parte, new Uso(enComun, deLaParte, 0, 0, 0))
                        .map(Motivo::name)
                        .orElse("ENTRA"))
                .isEqualTo(esperado);
    }

    @Test
    @DisplayName("limite · una sola cuenta y una sola red tienen su propio tope, tambien en la parte reservada")
    void porPersonaYPorRed() {
        assertThat(reparto.rechazo(Parte.INTERNO, new Uso(15, 15, 14, 0, 0))).isEmpty();
        assertThat(reparto.rechazo(Parte.INTERNO, new Uso(15, 15, 15, 0, 0))).contains(Motivo.PERSONA);
        assertThat(reparto.rechazo(Parte.ALTA, new Uso(20, 20, 0, 19, 0))).isEmpty();
        assertThat(reparto.rechazo(Parte.ALTA, new Uso(20, 20, 0, 20, 0))).contains(Motivo.RED);
    }

    @Test
    @DisplayName("limite · el aviso sale una vez, al llegar al 80 por ciento")
    void avisaUnaVez() {
        assertThat(java.util.stream.IntStream.rangeClosed(1, 150).filter(n -> reparto.cruzaElAviso(n, 150)))
                .containsExactly(120);
        assertThat(java.util.stream.IntStream.rangeClosed(1, 3).filter(n -> reparto.cruzaElAviso(n, 3)))
                .containsExactly(3);
    }

    @Test
    @DisplayName("invalido · un tope en cero o un porcentaje imposible no arranca")
    void noArranca() {
        assertThatThrownBy(() -> PiezasDeOperador.reparto(60, 20, 40, 30, 0, 15, 20))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new RepartoDeCorreos(reparto.partes(), 20, 1, 101))
                .isInstanceOf(IllegalStateException.class);
    }
}
