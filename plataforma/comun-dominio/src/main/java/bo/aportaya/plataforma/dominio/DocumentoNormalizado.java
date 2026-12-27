package bo.aportaya.plataforma.dominio;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Un documento listo para comparar (condicion 125): el numero por un lado y la extension y el complemento por otro. Es la unica
 * normalizacion: la usan personas, negocios y beneficiario final.
 *
 * <p>«1234567 LP», «1.234.567-LP» y «1234567» tienen el mismo numero. Que difieran la extension o el complemento no lo
 * descarta: lo deja para que lo revise una persona. El valor nunca se persiste ni se loguea (regla 90.2.1).
 */
public final class DocumentoNormalizado {

    public enum Comparacion {
        /** Mismo numero, misma extension y mismo complemento. */
        IGUAL,
        /** Mismo numero, pero la extension o el complemento difieren o no se conocen de los dos lados. */
        MISMO_NUMERO,
        DISTINTO
    }

    /** Las de {@code ck_documento_identidad_lugar_expedicion}. */
    private static final Set<String> EXTENSIONES = Set.of("BE", "CB", "CH", "LP", "OR", "PD", "PT", "SC", "TJ");

    /** El complemento que da el SEGIP a un numero repetido: una cifra y una letra. */
    private static final Pattern COMPLEMENTO = Pattern.compile("\\d[A-Z]");

    private static final Pattern PEGADOS = Pattern.compile("(\\d{4,}?)(\\d[A-Z])?([A-Z]{2})?");

    private final String numero;
    private final String extension;
    private final String complemento;

    private DocumentoNormalizado(String numero, String extension, String complemento) {
        this.numero = numero;
        this.extension = extension;
        this.complemento = complemento;
    }

    public static DocumentoNormalizado de(String original) {
        return de(original, null, null);
    }

    /** {@code extension} y {@code complemento} mandan si vienen aparte; si no, se leen del propio texto. */
    public static DocumentoNormalizado de(String original, String extension, String complemento) {
        List<String> partes = new ArrayList<>(Arrays.asList(limpio(original).split(" ")));
        String ext = soloAlfanumerico(extension);
        String comp = soloAlfanumerico(complemento);
        for (int i = partes.size() - 1; i > 0; i--) {
            String parte = partes.get(i);
            if (EXTENSIONES.contains(parte)) {
                ext = ext.isEmpty() ? parte : ext;
                partes.remove(i);
            } else if (COMPLEMENTO.matcher(parte).matches()) {
                comp = comp.isEmpty() ? parte : comp;
                partes.remove(i);
            }
        }
        if (partes.size() > 1 && EXTENSIONES.contains(partes.getFirst())) {
            ext = ext.isEmpty() ? partes.getFirst() : ext;
            partes.removeFirst();
        }
        String numero = String.join("", partes);
        Matcher pegado = PEGADOS.matcher(numero);
        if (pegado.matches() && (pegado.group(3) == null || EXTENSIONES.contains(pegado.group(3)))) {
            numero = pegado.group(1);
            comp = comp.isEmpty() ? Optional.ofNullable(pegado.group(2)).orElse("") : comp;
            ext = ext.isEmpty() ? Optional.ofNullable(pegado.group(3)).orElse("") : ext;
        }
        return new DocumentoNormalizado(numero.replaceFirst("^0+(?=.)", ""), ext, comp);
    }

    private static String limpio(String original) {
        if (original == null) {
            return "";
        }
        return Normalizer.normalize(original, Normalizer.Form.NFKD)
                .replaceAll("\\p{M}", "")
                .toUpperCase(Locale.ROOT)
                .replace(".", "")
                .replaceAll("[^A-Z0-9]+", " ")
                .trim();
    }

    private static String soloAlfanumerico(String original) {
        return limpio(original).replace(" ", "");
    }

    public boolean estaVacio() {
        return numero.isEmpty();
    }

    public String numero() {
        return numero;
    }

    /** El departamento que lo emitio; vacia si no se conoce. */
    public String extension() {
        return extension;
    }

    public String complemento() {
        return complemento;
    }

    public Comparacion comparar(DocumentoNormalizado otro) {
        if (estaVacio() || !numero.equals(otro.numero)) {
            return Comparacion.DISTINTO;
        }
        boolean mismaExtension = !extension.isEmpty() && extension.equals(otro.extension);
        return mismaExtension && complemento.equals(otro.complemento) ? Comparacion.IGUAL : Comparacion.MISMO_NUMERO;
    }

    @Override
    public String toString() {
        return "DocumentoNormalizado[REDACTADO]";
    }
}
