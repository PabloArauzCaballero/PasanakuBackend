package bo.aportaya.auditoria;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.IntPredicate;
import java.util.stream.IntStream;

/**
 * Quien conoce todo lo visible y sabe que operaciones suma cada valor. La incognita es el importe de cada operacion; cada valor
 * visible es una ecuacion. Un valor se despeja si sale de sumar y restar ecuaciones multiplicadas por algo: eliminacion de
 * Gauss, exacta porque se hace modulo un primo.
 */
final class Atacante {

    private static final long PRIMO = 1_000_000_007L;

    private final int incognitas;
    private final List<long[]> base = new ArrayList<>();
    private final List<Integer> pivotes = new ArrayList<>();

    Atacante(int incognitas) {
        this.incognitas = incognitas;
    }

    /** Conoce el valor de esa suma. {@code false}: ya la podia calcular. */
    boolean conoce(int[] suma) {
        return agregar(modulo(suma));
    }

    boolean despeja(int[] suma) {
        return Arrays.stream(reducir(modulo(suma))).allMatch(c -> c == 0);
    }

    /**
     * Si alguna cuenta con lo que conoce habla SOLO de esas incognitas. Es exacto: existe si, al borrarlas, las ecuaciones dejan
     * de ser independientes.
     */
    boolean aisla(IntPredicate cuales) {
        int[] otras = IntStream.range(0, incognitas).filter(cuales.negate()).toArray();
        var sinEllas = new Atacante(otras.length);
        return base.stream()
                .map(fila -> Arrays.stream(otras).mapToLong(i -> fila[i]).toArray())
                .anyMatch(fila -> !sinEllas.agregar(fila));
    }

    /** Los grupos de cuatro personas de los que alguna combinacion de lo visible habla sin mezclar a nadie mas. */
    List<String> gruposAislados(OperacionesSinteticas operaciones) {
        List<String> hallados = new ArrayList<>();
        int n = OperacionesSinteticas.CON_IMPORTES;
        for (int a = 0; a < n; a++) {
            for (int b = a + 1; b < n; b++) {
                for (int c = b + 1; c < n; c++) {
                    for (int d = c + 1; d < n; d++) {
                        if (aisla(operaciones.importesDe(a, b, c, d)::get)) {
                            hallados.add("personas %d, %d, %d y %d".formatted(a, b, c, d));
                        }
                    }
                }
            }
        }
        return hallados;
    }

    private boolean agregar(long[] fila) {
        long[] resto = reducir(fila);
        int pivote = 0;
        while (pivote < incognitas && resto[pivote] == 0) {
            pivote++;
        }
        if (pivote == incognitas) {
            return false;
        }
        long inverso = potencia(resto[pivote], PRIMO - 2);
        for (int i = 0; i < incognitas; i++) {
            resto[i] = resto[i] * inverso % PRIMO;
        }
        base.add(resto);
        pivotes.add(pivote);
        return true;
    }

    private long[] reducir(long[] fila) {
        long[] resto = fila.clone();
        for (int f = 0; f < base.size(); f++) {
            long factor = resto[pivotes.get(f)];
            if (factor != 0) {
                long[] otra = base.get(f);
                for (int i = 0; i < incognitas; i++) {
                    resto[i] = Math.floorMod(resto[i] - factor * otra[i], PRIMO);
                }
            }
        }
        return resto;
    }

    private static long[] modulo(int[] suma) {
        return Arrays.stream(suma).mapToLong(c -> Math.floorMod(c, PRIMO)).toArray();
    }

    private static long potencia(long valor, long exponente) {
        long r = 1;
        for (long b = valor, e = exponente; e > 0; e >>= 1, b = b * b % PRIMO) {
            if ((e & 1) == 1) {
                r = r * b % PRIMO;
            }
        }
        return r;
    }
}
