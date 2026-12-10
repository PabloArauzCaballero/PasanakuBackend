package bo.aportaya.transparencia.dominio;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * F3.S7.M1 · «dos personas con los mismos hechos tienen la misma calificacion»: la funcion es pura, sin identidad,
 * reloj ni orden de entrada como insumo. Datos sinteticos; pesos y escala son DATO del llamador (no una propuesta).
 * Tres niveles: correcto (mismos hechos → mismo resultado), limite (el orden de las mediciones no cambia el total; justo
 * en el minimo de eventos ya hay historial), invalido (un evento menos que el minimo → SIN_HISTORIAL, no un castigo).
 */
class PuntajeDeReputacionDeterminismoTest {

    private static final List<PuntajeDeReputacion.Factor> FACTORES = List.of(
            new PuntajeDeReputacion.Factor("PUNTUALIDAD", new BigDecimal("0.60"), new BigDecimal("300"), false),
            new PuntajeDeReputacion.Factor("CICLOS_COMPLETOS", new BigDecimal("0.40"), new BigDecimal("200"), false));
    private static final List<PuntajeDeReputacion.Corte> ESCALA = List.of(
            new PuntajeDeReputacion.Corte("ALTO", new BigDecimal("600")),
            new PuntajeDeReputacion.Corte("BAJO", BigDecimal.ZERO));

    private static PuntajeDeReputacion.Medicion m(String codigo, String crudo, String norm) {
        return new PuntajeDeReputacion.Medicion(codigo, new BigDecimal(crudo), new BigDecimal(norm));
    }

    private static PuntajeDeReputacion.Resultado calcular(int eventos, List<PuntajeDeReputacion.Medicion> mediciones) {
        return PuntajeDeReputacion.calcular(
                new BigDecimal("500"),
                BigDecimal.ZERO,
                new BigDecimal("1000"),
                5,
                eventos,
                FACTORES,
                mediciones,
                List.of(),
                ESCALA);
    }

    @Test
    @DisplayName("correcto: dos personas con los mismos hechos reciben el mismo puntaje, componentes y nivel")
    void mismosHechosMismaCalificacion() {
        var hechos = List.of(m("PUNTUALIDAD", "10", "0.9000"), m("CICLOS_COMPLETOS", "2", "0.5000"));

        var a = calcular(8, hechos);
        var b = calcular(8, List.copyOf(hechos));

        assertThat(a).isEqualTo(b);
        assertThat(a.nivelDeConfianza()).isNotEqualTo("SIN_HISTORIAL");
    }

    @Test
    @DisplayName(
            "limite: el orden de las mediciones no cambia el total; con exactamente el minimo de eventos ya hay historial")
    void ordenYMinimo() {
        var uno = calcular(5, List.of(m("PUNTUALIDAD", "10", "0.9000"), m("CICLOS_COMPLETOS", "2", "0.5000")));
        var otro = calcular(5, List.of(m("CICLOS_COMPLETOS", "2", "0.5000"), m("PUNTUALIDAD", "10", "0.9000")));

        assertThat(uno.puntaje()).isEqualByComparingTo(otro.puntaje());
        assertThat(uno.nivelDeConfianza()).isNotEqualTo("SIN_HISTORIAL");
    }

    @Test
    @DisplayName("invalido: un evento menos que el minimo → SIN_HISTORIAL con el puntaje base, no un castigo")
    void sinHistorial() {
        var r = calcular(4, List.of(m("PUNTUALIDAD", "10", "0.9000")));

        assertThat(r.nivelDeConfianza()).isEqualTo("SIN_HISTORIAL");
        assertThat(r.puntaje()).isEqualByComparingTo("500.00");
    }
}
