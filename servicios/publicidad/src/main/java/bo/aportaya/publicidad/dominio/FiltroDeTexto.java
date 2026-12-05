package bo.aportaya.publicidad.dominio;

import java.text.Normalizer;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * El filtro automatico de resenas, respuestas y sugerencias (MKT Ola 1, CU-141 y CU-142, decision D8 de Pablo): lo
 * que se publica sale con las groserias y los datos personales enmascarados como {@code ***}.
 *
 * <p>Enmascara cuatro cosas: correos, numeros de telefono o de documento (siete digitos o mas, con o sin separadores,
 * o cualquier numero precedido de «CI»/«C.I.»/«NIT»), y las palabras de una lista corta de groserias. La lista es un
 * <b>catalogo INTERNO</b> de AportaYa, escrito para este filtro: no es una lista oficial ni de terceros, y se amplia o
 * se mueve a una semilla administrable en la Ola 2 (ambiguedad A7 de DECISIONES.md, a confirmar con Pablo y legal).
 *
 * <p>Es puro: no loguea nada. El texto original nunca sale de aca salvo enmascarado (regla 90.2.1), y quien lo llama
 * tampoco lo loguea. Un precio como «120.00» (cinco digitos) no se toca; un monto de siete digitos o mas si, y es el
 * precio conocido de no tener contexto: se prefiere tapar un numero de mas que publicar un telefono.
 */
public final class FiltroDeTexto {

    /** Lo que reemplaza cada pieza enmascarada. */
    public static final String MASCARA = "***";

    private static final Pattern CORREO =
            Pattern.compile("[\\p{L}\\p{N}._%+-]+@[\\p{L}\\p{N}-]+(?:\\.[\\p{L}\\p{N}-]+)+");

    /** «CI 1234567 LP», «C.I.: 12345», «NIT 1020304050»: el numero que sigue a la sigla es un documento. */
    private static final Pattern DOCUMENTO_CON_SIGLA =
            Pattern.compile("(?iu)\\b(?:c\\.?\\s?i|nit)\\.?\\s*(?:n[º°o]\\.?)?\\s*[:#-]?\\s*\\d[\\d .-]*\\d");

    /**
     * Siete digitos o mas, admitiendo espacios, puntos, guiones o parentesis entre ellos y un «+» al principio: un
     * celular boliviano (8), un fijo con codigo de area, un carnet. No empieza ni termina en separador.
     */
    private static final Pattern NUMERO_LARGO = Pattern.compile("\\+?\\(?\\d(?:[\\s.()-]{0,2}\\d){6,}");

    private static final Pattern PALABRA = Pattern.compile("\\p{L}+");

    /** Catalogo interno (ver la nota de la clase). Se compara sin acentos y en minusculas; plural con «s»/«es». */
    private static final Set<String> GROSERIAS = Set.of(
            "mierda",
            "carajo",
            "puta",
            "puto",
            "putas",
            "putos",
            "pendejo",
            "pendeja",
            "cabron",
            "cabrona",
            "imbecil",
            "idiota",
            "estupido",
            "estupida",
            "boludo",
            "boluda",
            "huevon",
            "huevona",
            "cojudo",
            "cojuda",
            "maricon",
            "concha",
            "chucha",
            "verga",
            "joder",
            "gilipollas",
            "malparido",
            "malparida");

    private FiltroDeTexto() {}

    /** El resultado: el texto ya enmascarado, si se enmascaro algo, y si queda algo legible para publicar. */
    public record Resultado(String texto, boolean filtrado) {

        /** Verdadero si despues de enmascarar no queda ninguna letra ni digito propio de la persona. */
        public boolean vacio() {
            return texto.replace(MASCARA, "").codePoints().noneMatch(Character::isLetterOrDigit);
        }
    }

    /** Filtra el texto. {@code null} no es un texto: quien lo llama decide si el campo es opcional. */
    public static Resultado filtrar(String texto) {
        if (texto == null) {
            throw new IllegalArgumentException("el texto a filtrar no puede ser nulo");
        }
        String paso = texto.strip();
        String correos = CORREO.matcher(paso).replaceAll(MASCARA);
        String documentos = DOCUMENTO_CON_SIGLA.matcher(correos).replaceAll(MASCARA);
        String numeros = NUMERO_LARGO.matcher(documentos).replaceAll(MASCARA);
        String limpio = sinGroserias(numeros);
        return new Resultado(limpio, !limpio.equals(paso));
    }

    private static String sinGroserias(String texto) {
        Matcher m = PALABRA.matcher(texto);
        StringBuilder salida = new StringBuilder(texto.length());
        while (m.find()) {
            m.appendReplacement(salida, esGroseria(m.group()) ? Matcher.quoteReplacement(MASCARA) : "$0");
        }
        m.appendTail(salida);
        return salida.toString();
    }

    static boolean esGroseria(String palabra) {
        String base = sinAcentos(palabra);
        if (GROSERIAS.contains(base)) {
            return true;
        }
        if (base.endsWith("es") && GROSERIAS.contains(base.substring(0, base.length() - 2))) {
            return true;
        }
        return base.endsWith("s") && GROSERIAS.contains(base.substring(0, base.length() - 1));
    }

    private static String sinAcentos(String palabra) {
        return Normalizer.normalize(palabra, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT);
    }
}
