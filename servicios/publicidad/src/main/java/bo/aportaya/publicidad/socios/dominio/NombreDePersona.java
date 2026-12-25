package bo.aportaya.publicidad.socios.dominio;

import java.text.Normalizer;
import java.util.Arrays;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Si dos nombres pueden ser de la misma persona (R-PUB-35): sin acentos ni mayusculas ni orden, todas las palabras del mas
 * corto estan en el otro y son al menos dos. Ante un homonimo se equivoca hacia el lado seguro: decide otra persona.
 */
public final class NombreDePersona {

    private static final int PALABRAS_MINIMAS = 2;

    private NombreDePersona() {}

    public static boolean puedeSerLaMisma(String uno, String otro) {
        Set<String> a = palabras(uno);
        Set<String> b = palabras(otro);
        Set<String> corto = a.size() <= b.size() ? a : b;
        Set<String> largo = a.size() <= b.size() ? b : a;
        return corto.size() >= PALABRAS_MINIMAS && largo.containsAll(corto);
    }

    private static Set<String> palabras(String nombre) {
        String plano = Normalizer.normalize(nombre, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT);
        return Arrays.stream(plano.split("[^\\p{L}]+"))
                .filter(p -> p.length() > 1)
                .collect(Collectors.toUnmodifiableSet());
    }
}
