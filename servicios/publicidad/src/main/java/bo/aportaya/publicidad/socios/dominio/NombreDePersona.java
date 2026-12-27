package bo.aportaya.publicidad.socios.dominio;

import java.text.Normalizer;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Cuanto se parece el nombre de una persona al de un dueno declarado (R-PUB-35), sin tildes, mayusculas, orden ni particulas.
 * Es una sospecha, nunca una identidad: la identidad la da el documento y la decide una persona de cumplimiento.
 */
public final class NombreDePersona {

    /** IGUAL: todas las palabras del mas corto estan en el otro, y son al menos dos. PARECIDO: un nombre y un apellido. */
    public enum Parecido {
        IGUAL,
        PARECIDO
    }

    private static final int PALABRAS_MINIMAS = 2;
    private static final int LARGO_PARA_UN_ERROR = 4;
    private static final int LARGO_PARA_DOS_ERRORES = 8;
    private static final Set<String> PARTICULAS =
            Set.of("de", "del", "la", "las", "los", "da", "do", "dos", "di", "vda", "viuda", "san", "santa");

    private NombreDePersona() {}

    public static Optional<Parecido> comparar(String nombres, String apellidos, String dueno) {
        Set<String> suyas = palabras(nombres + " " + apellidos);
        Set<String> otras = palabras(dueno);
        Set<String> corto = suyas.size() <= otras.size() ? suyas : otras;
        Set<String> largo = suyas.size() <= otras.size() ? otras : suyas;
        if (corto.size() >= PALABRAS_MINIMAS && largo.containsAll(corto)) {
            return Optional.of(Parecido.IGUAL);
        }
        return unoDeCada(palabras(nombres), palabras(apellidos), otras)
                ? Optional.of(Parecido.PARECIDO)
                : Optional.empty();
    }

    /** Un nombre y un apellido suyos, en dos palabras distintas del otro. Sin apellido cargado, dos cualesquiera. */
    private static boolean unoDeCada(Set<String> nombres, Set<String> apellidos, Set<String> otras) {
        for (String nombre : nombres) {
            for (String otra : otras) {
                if (casiIgual(nombre, otra)) {
                    Set<String> resto = new HashSet<>(otras);
                    resto.remove(otra);
                    Set<String> segundas = new HashSet<>(apellidos.isEmpty() ? nombres : apellidos);
                    segundas.remove(nombre);
                    if (segundas.stream().anyMatch(s -> resto.stream().anyMatch(r -> casiIgual(s, r)))) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private static boolean casiIgual(String a, String b) {
        int largo = Math.min(a.length(), b.length());
        int errores = largo >= LARGO_PARA_DOS_ERRORES ? 2 : largo >= LARGO_PARA_UN_ERROR ? 1 : 0;
        return Math.abs(a.length() - b.length()) <= errores && distancia(a, b) <= errores;
    }

    /** Letras de mas, de menos, cambiadas o dadas vuelta (Damerau-Levenshtein, alineacion optima). */
    private static int distancia(String a, String b) {
        int[][] d = new int[a.length() + 1][b.length() + 1];
        for (int i = 0; i <= a.length(); i++) {
            for (int j = 0; j <= b.length(); j++) {
                if (i == 0 || j == 0) {
                    d[i][j] = i + j;
                    continue;
                }
                int cambio = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                d[i][j] = Math.min(d[i - 1][j - 1] + cambio, Math.min(d[i - 1][j], d[i][j - 1]) + 1);
                if (i > 1 && j > 1 && a.charAt(i - 1) == b.charAt(j - 2) && a.charAt(i - 2) == b.charAt(j - 1)) {
                    d[i][j] = Math.min(d[i][j], d[i - 2][j - 2] + 1);
                }
            }
        }
        return d[a.length()][b.length()];
    }

    private static Set<String> palabras(String nombre) {
        String plano = Normalizer.normalize(nombre, Normalizer.Form.NFD)
                .replaceAll("[\\p{M}'\u2019\u00b4`]", "")
                .toLowerCase(Locale.ROOT);
        List<String> todas = Arrays.stream(plano.split("[^\\p{L}]+"))
                .filter(p -> p.length() > 1)
                .toList();
        return todas.stream().filter(p -> !PARTICULAS.contains(p)).collect(Collectors.toUnmodifiableSet());
    }
}
