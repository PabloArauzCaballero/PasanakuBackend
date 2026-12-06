package bo.aportaya.cumplimiento.cribados.dominio;

import java.text.Normalizer;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Un nombre listo para cotejar contra una lista restrictiva (CU-143, D11).
 *
 * <p>Sin acentos, sin mayusculas, sin puntuacion y con un solo espacio entre palabras: «Ñandú S.R.L.» y «NANDU SRL»
 * son el mismo nombre. Los puntos se quitan sin dejar espacio («S.R.L.» → «srl») y el resto de la puntuacion se
 * vuelve espacio («Gomez-Arce» → «gomez arce»). El valor nunca se persiste ni se loguea (regla 90.2.1): vive lo que
 * dura el cotejo.
 *
 * <p>Ademas del valor, el <b>nucleo</b> (R0-H9): el nombre SIN la forma societaria y con sus palabras ORDENADAS, para
 * que quitar «SRL» o cambiar el orden de las palabras no evada el cotejo («Restringida Empresa Sintetica» y «Empresa
 * Sintetica Restringida SRL» tienen el mismo nucleo). Las formas societarias son los tipos de sociedad comercial del
 * Codigo de Comercio de Bolivia (Decreto Ley 14379: colectiva, en comandita simple, de responsabilidad limitada,
 * anonima, anonima mixta, en comandita por acciones, asociacion accidental), la empresa unipersonal y sus siglas
 * usuales; «SAS» se agrega por uso regional. Lista PROPUESTA por el lote L3: la confirma cumplimiento.
 */
public final class NombreNormalizado {

    /** Formas societarias de varias palabras, ya normalizadas; se quitan antes que las siglas. */
    private static final List<String> FORMAS_LARGAS = List.of(
            "sociedad de responsabilidad limitada",
            "sociedad en comandita por acciones",
            "sociedad en comandita simple",
            "sociedad anonima mixta",
            "sociedad anonima",
            "sociedad colectiva",
            "asociacion accidental",
            "empresa unipersonal");

    /** Siglas societarias, como palabra entera (nunca dentro de otra: «casa» no pierde su «sa»). */
    private static final Set<String> SIGLAS = Set.of("srl", "sa", "sam", "sca", "scs", "sc", "ltda", "eu", "sas");

    private final String valor;
    private final String nucleo;

    private NombreNormalizado(String valor) {
        this.valor = valor;
        this.nucleo = nucleoDe(valor);
    }

    private static String nucleoDe(String valor) {
        String sinFormas = " " + valor + " ";
        for (String forma : FORMAS_LARGAS) {
            sinFormas = sinFormas.replace(" " + forma + " ", " ");
        }
        return Arrays.stream(sinFormas.trim().split(" "))
                .filter(palabra -> !palabra.isEmpty() && !SIGLAS.contains(palabra))
                .sorted()
                .collect(Collectors.joining(" "));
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

    /** El nombre sin forma societaria y con las palabras ordenadas (vacio si solo era una forma societaria). */
    public String nucleo() {
        return nucleo;
    }

    /**
     * La mayor similitud entre el nombre completo y el nucleo (R0-H9): el nucleo solo cuenta si los dos lo tienen. Asi
     * una variante con o sin «SRL», o con las palabras en otro orden, se coteja igual que la grafia exacta.
     */
    public double similitudParaCotejo(NombreNormalizado otro) {
        double completa = similitudCon(otro);
        if (nucleo.isEmpty() || otro.nucleo.isEmpty()) {
            return completa;
        }
        return Math.max(completa, similitud(nucleo, otro.nucleo));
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
