package bo.aportaya.cumplimiento.cribados.dominio;

import java.text.Normalizer;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * Un nombre listo para cotejar contra una lista restrictiva (CU-143, D11).
 *
 * <p>Sin acentos, sin mayusculas, sin puntuacion y con un solo espacio entre palabras: «Ñandú S.R.L.» y «NANDU SRL»
 * son el mismo nombre. Los puntos se quitan sin dejar espacio («S.R.L.» → «srl») y el resto de la puntuacion se
 * vuelve espacio («Gomez-Arce» → «gomez arce»). El valor nunca se persiste ni se loguea (regla 90.2.1): vive lo que
 * dura el cotejo.
 *
 * <p>Ademas del valor, el <b>nucleo</b> (R0-H9): el nombre sin las palabras sin peso y con las demas ORDENADAS. Cuales son
 * esas palabras es parte de la configuracion reservada ({@link CriteriosDeCotejo}).
 */
public final class NombreNormalizado {

    private final String valor;

    private NombreNormalizado(String valor) {
        this.valor = valor;
    }

    public static NombreNormalizado de(String original) {
        Objects.requireNonNull(original, "original");
        String sinAcentos = Normalizer.normalize(original, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        String limpio = sinAcentos
                .toLowerCase(Locale.ROOT)
                .replace(".", "")
                .replaceAll("[^a-z0-9]+", " ")
                .trim();
        return new NombreNormalizado(limpio);
    }

    public String valor() {
        return valor;
    }

    public boolean estaVacio() {
        return valor.isEmpty();
    }

    /** El nombre sin las palabras sin peso y con las demas ordenadas (vacio si no queda ninguna). */
    public String nucleo(List<String> palabrasSinPeso) {
        String resto = " " + valor + " ";
        // Primero las frases mas largas: una corta no parte a otra que la contiene.
        for (String frase : palabrasSinPeso.stream()
                .sorted(Comparator.comparingInt(String::length).reversed())
                .toList()) {
            resto = resto.replace(" " + frase + " ", " ");
        }
        return Arrays.stream(resto.trim().split(" "))
                .filter(palabra -> !palabra.isEmpty())
                .sorted()
                .collect(Collectors.joining(" "));
    }

    /** La mayor similitud entre el nombre completo y el nucleo (R0-H9): el nucleo solo cuenta si los dos lo tienen. */
    public double similitudParaCotejo(NombreNormalizado otro, List<String> palabrasSinPeso) {
        double completa = similitudCon(otro);
        String nucleo = nucleo(palabrasSinPeso);
        String otroNucleo = otro.nucleo(palabrasSinPeso);
        if (nucleo.isEmpty() || otroNucleo.isEmpty()) {
            return completa;
        }
        return Math.max(completa, similitud(nucleo, otroNucleo));
    }

    /**
     * Similitud entre 0 y 1 por distancia de edicion (Levenshtein) sobre el largo mayor: 1 es identico. Lo usa el
     * cotejo difuso para no dejar pasar una variante de escritura («Nandu» / «Nandú» / «Nanndu»).
     */
    public double similitudCon(NombreNormalizado otro) {
        return similitud(valor, otro.valor);
    }

    private static double similitud(String a, String b) {
        int mayor = Math.max(a.length(), b.length());
        if (mayor == 0) {
            return 1.0;
        }
        return 1.0 - ((double) distancia(a, b) / mayor);
    }

    private static int distancia(String a, String b) {
        int[] previa = new int[b.length() + 1];
        int[] actual = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) {
            previa[j] = j;
        }
        for (int i = 1; i <= a.length(); i++) {
            actual[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                int costo = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                actual[j] = Math.min(Math.min(actual[j - 1] + 1, previa[j] + 1), previa[j - 1] + costo);
            }
            int[] cambio = previa;
            previa = actual;
            actual = cambio;
        }
        return previa[b.length()];
    }

    @Override
    public boolean equals(Object otro) {
        return otro instanceof NombreNormalizado n && n.valor.equals(valor);
    }

    @Override
    public int hashCode() {
        return valor.hashCode();
    }

    @Override
    public String toString() {
        return "NombreNormalizado[REDACTADO]";
    }
}
