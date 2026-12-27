package bo.aportaya.nucleofinanciero.dominio;

import java.math.BigDecimal;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Si el saldo que sello un cierre se explica con el libro (CU-15).
 *
 * <p>Una operacion toma su hora al empezar y se ve recien al confirmar. Las que estaban en curso cuando corrio el cierre
 * pudieron quedar adentro o afuera, y no siempre en orden: una de las 10:00:01 confirma antes que una de las 10:00:00. Por
 * eso vale cualquier combinacion de ellas, y ninguna otra cosa: lo anterior al cierre tiene que estar entero.
 */
public final class SaldoAlCerrar {

    /** Hasta aca se prueban todas las combinaciones; con mas operaciones en esos minutos, solo las que siguen el orden. */
    private static final int COMBINACIONES_A_PROBAR = 10_000;

    private SaldoAlCerrar() {}

    /**
     * @param antes el saldo con todo lo anterior a esos minutos
     * @param enCurso lo que sumo o resto cada operacion de esos minutos, en orden
     */
    public static boolean explica(BigDecimal sellado, BigDecimal antes, List<BigDecimal> enCurso) {
        BigDecimal buscado = sellado.stripTrailingZeros();
        BigDecimal corrido = antes;
        Set<BigDecimal> posibles = new HashSet<>(Set.of(antes.stripTrailingZeros()));
        for (BigDecimal neto : enCurso) {
            corrido = corrido.add(neto);
            if (corrido.compareTo(sellado) == 0) {
                return true;
            }
            if (posibles.size() <= COMBINACIONES_A_PROBAR) {
                for (BigDecimal previo : List.copyOf(posibles)) {
                    posibles.add(previo.add(neto).stripTrailingZeros());
                }
            }
        }
        return posibles.contains(buscado);
    }
}
