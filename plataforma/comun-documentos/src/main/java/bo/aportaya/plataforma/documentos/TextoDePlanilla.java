package bo.aportaya.plataforma.documentos;

/**
 * Un texto que ninguna planilla ejecuta (OWASP CSV Injection). El concepto de un movimiento lo puede haber escrito OTRA
 * persona, y quien abre el archivo elige el separador: con «;», «pago;=1+1» se parte y la segunda parte queda como formula
 * aunque el renglon lleve comillas. Por eso se mira el comienzo del texto y tambien lo que sigue a cada separador posible.
 *
 * <p>Se recorre una sola vez, letra por letra: una expresion regular con estas vueltas es cuadratica ante un texto hostil.
 */
final class TextoDePlanilla {

    /** Los que ofrece una planilla al importar, y los saltos de linea. */
    private static final String SEPARADORES = ";,|\t\r\n";
    /** Los cuatro ultimos son los signos de ancho completo, que hay planillas que leen como los comunes. */
    private static final String SIGNOS = "=+-@\uFF1D\uFF0B\uFF0D\uFF20";
    /** Letras que se ven vacias y no son espacios para Unicode: los rellenos del coreano. */
    private static final String RELLENOS = "\u3164\u115F\u1160\uFFA0";

    private static final char TEXTO = '\'';

    private TextoDePlanilla() {}

    static String neutralizar(String valor) {
        if (valor.isEmpty()) {
            return valor;
        }
        var salida = new StringBuilder(valor.length() + 1);
        if ("\t\r\n".indexOf(valor.charAt(0)) >= 0) {
            salida.append(TEXTO);
        }
        boolean comienzo = true;
        for (int i = 0; i < valor.length(); ) {
            int c = valor.codePointAt(i);
            if (SEPARADORES.indexOf(c) >= 0) {
                comienzo = true;
            } else if (SIGNOS.indexOf(c) >= 0) {
                if (comienzo) {
                    // Pegada al signo y no antes de los invisibles: entre ellos puede haber otro separador.
                    salida.append(TEXTO);
                }
                comienzo = false;
            } else if (!noSeVe(c)) {
                comienzo = false;
            }
            salida.appendCodePoint(c);
            i += Character.charCount(c);
        }
        return salida.toString();
    }

    /** Lo que una planilla puede saltear antes del signo. Las comillas dobles tambien: segun el separador, las quita. */
    private static boolean noSeVe(int c) {
        return c == '"'
                || Character.isWhitespace(c)
                || Character.isSpaceChar(c)
                || Character.isISOControl(c)
                || Character.getType(c) == Character.FORMAT
                || RELLENOS.indexOf(c) >= 0;
    }
}
