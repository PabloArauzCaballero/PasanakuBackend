package bo.aportaya.auditoria;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.auditoria.aplicacion.CU98PublicarTablero.Indicador;
import bo.aportaya.auditoria.aplicacion.RegistroDeIndicadores.Detras;
import bo.aportaya.auditoria.dominio.PublicacionParaLasAreas.MotivoOculto;
import bo.aportaya.auditoria.dominio.Publico;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * ADR-098 · el P1 de R5: restando dos cierres de un saldo se estima lo de quien salio, aunque cada cierre tenga bastante gente. El
 * servicio manda lo que mide de verdad y no avisa que es solo para el libro: lo tiene que decidir {@code auditoria}.
 */
class CUAtaqueAUnSaldoTest extends BaseDeOcultamiento {

    private static final List<String> CIERRES = List.of("2044-05", "2044-06", "2044-07");

    @Test
    @DisplayName(
            "ataque: una persona paga 4.000 y entran cinco con 20; la resta la delata, y las áreas no ven el saldo")
    void quienSale() {
        saldo("2044-05", "14000.00", 11, "225");
        saldo("2044-06", "10100.00", 5, "300");

        assertThat(seEstima(Publico.LIBRO, "4000.00"))
                .as("el control: la resta sirve")
                .isTrue();
        assertThat(seEstima(Publico.AREAS, "4000.00")).isFalse();
        nadaParaLasAreas();
    }

    @Test
    @DisplayName("ataque: con tres cierres, los cinco que entran y salen no tapan a la única persona que cambió")
    void tresCierres() {
        // Entre un cierre y el que sigue cambian cinco personas o mas; entre el primero y el tercero, solo la de 700.
        saldo("2044-05", "10000.00", 10, "800");
        saldo("2044-06", "15000.00", 5, "300");
        saldo("2044-07", "10700.00", 6, "300");

        assertThat(seEstima(Publico.LIBRO, "700.00"))
                .as("el control: la resta sirve")
                .isTrue();
        assertThat(seEstima(Publico.AREAS, "700.00")).isFalse();
        nadaParaLasAreas();
    }

    private void saldo(String cierre, String valor, long personas, String margen) {
        llega(cierre, valor, "BOB", new Detras(personas, true, new BigDecimal(margen)), false);
    }

    /** Si dos cierres que ve ese publico difieren en lo de esa persona, con menos del 25 % de error. */
    private boolean seEstima(Publico publico, String deUnaPersona) {
        var buscado = new BigDecimal(deUnaPersona);
        List<BigDecimal> vistos = new ArrayList<>();
        CIERRES.forEach(c -> tablero(publico, c).stream()
                .filter(i -> i.codigo().equals(codigo))
                .forEach(i -> {
                    i.valor().ifPresent(vistos::add);
                    i.serie().forEach(p -> vistos.add(p.valor()));
                }));
        return vistos.stream()
                .flatMap(a ->
                        vistos.stream().map(b -> a.subtract(b).subtract(buscado).abs()))
                .anyMatch(error -> error.multiply(BigDecimal.valueOf(4)).compareTo(buscado) < 0);
    }

    /** Ni el valor, ni cuanto cambio, ni la serie, ni cuantos casos. */
    private void nadaParaLasAreas() {
        for (String cierre : CIERRES) {
            tablero(Publico.AREAS, cierre).stream()
                    .filter(i -> i.codigo().equals(codigo))
                    .forEach(CUAtaqueAUnSaldoTest::sinNada);
        }
    }

    private static void sinNada(Indicador i) {
        assertThat(i.oculto()).contains(MotivoOculto.SOLO_LIBRO);
        assertThat(i.valor()).isEmpty();
        assertThat(i.variacionPeriodoAnterior()).isEmpty();
        assertThat(i.serie()).isEmpty();
        assertThat(i.casos()).isEmpty();
    }
}
