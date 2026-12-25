package bo.aportaya.auditoria;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.auditoria.OperacionesSinteticas.Hecho;
import bo.aportaya.auditoria.aplicacion.CU98PublicarTablero.Indicador;
import bo.aportaya.auditoria.aplicacion.RegistroDeIndicadores.Detras;
import bo.aportaya.auditoria.dominio.Publico;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.function.Predicate;
import java.util.stream.IntStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * ADR-098 · un indicador que contiene a otro. Los aportes cobrados incluyen a los que se pagaron tarde: cada uno puede tener
 * gente de sobra detras, y la resta ser lo de dos personas que pagaron a tiempo. Datos sinteticos.
 */
class CUAtaqueDeUnoDentroDeOtroTest extends BaseDeOcultamiento {

    private static final int A_TIEMPO = 2;

    private OperacionesSinteticas operaciones;

    @ParameterizedTest(name = "semilla {0}")
    @ValueSource(longs = {20261225, 7, 404})
    @DisplayName("ataque: si el que contiene a otro va solo para el libro, la resta no se puede hacer")
    void elQueContieneNoSeVe(long semilla) {
        var atacante = conLoQueVeUnArea(semilla, true);

        assertThat(atacante.gruposAislados(operaciones)).isEmpty();
    }

    @ParameterizedTest(name = "semilla {0}")
    @ValueSource(longs = {20261225, 7, 404})
    @DisplayName(
            "control: con los dos a la vista, aunque cada uno cumpla el mínimo, el atacante llega a los dos de la resta")
    void conLosDosSeDespeja(long semilla) {
        var atacante = conLoQueVeUnArea(semilla, false);

        assertThat(atacante.gruposAislados(operaciones)).isNotEmpty();
    }

    /** Los aportes de cada mes y, aparte, los que se pagaron tarde: todos menos los de las dos personas puntuales. */
    private Atacante conLoQueVeUnArea(long semilla, boolean soloLibro) {
        operaciones = new OperacionesSinteticas(semilla);
        var atacante = new Atacante(operaciones.incognitas());
        int visibles = publicar(atacante, h -> h.persona() >= A_TIEMPO, false);
        assertThat(visibles).as("lo pagado tarde se ve").isPositive();
        int conTodo = publicar(atacante, h -> true, soloLibro);
        assertThat(conTodo > 0).as("lo cobrado se ve solo si no es del libro").isEqualTo(!soloLibro);
        return atacante;
    }

    private int publicar(Atacante atacante, Predicate<Hecho> cuales, boolean soloLibro) {
        definicion();
        IntStream.rangeClosed(1, 12).forEach(mes -> {
            List<Hecho> hechos = delMes(mes, cuales);
            casos = hechos.size();
            long personas = OperacionesSinteticas.personas(hechos, periodo(mes));
            llega(
                    periodo(mes),
                    BigDecimal.valueOf(OperacionesSinteticas.total(hechos), 2).toString(),
                    "BOB",
                    new Detras(personas, false, HOLGADO),
                    soloLibro);
        });
        int visibles = 0;
        for (int mes = 1; mes <= 12; mes++) {
            boolean seVe = tablero(Publico.AREAS, periodo(mes)).stream()
                    .filter(i -> i.codigo().equals(codigo))
                    .map(Indicador::valor)
                    .anyMatch(v -> v.isPresent());
            if (seVe) {
                atacante.conoce(operaciones.suma(delMes(mes, cuales)));
                visibles++;
            }
        }
        return visibles;
    }

    private List<Hecho> delMes(int mes, Predicate<Hecho> cuales) {
        return operaciones.de("CARGADO", periodo(mes), LocalDate.MAX).stream()
                .filter(cuales)
                .toList();
    }

    private static String periodo(int mes) {
        return "%d-%02d".formatted(OperacionesSinteticas.ANIO, mes);
    }
}
