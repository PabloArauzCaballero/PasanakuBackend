package bo.aportaya.plataforma.documentos;

/**
 * Un texto que ninguna planilla ejecuta (OWASP CSV Injection). El concepto de un movimiento lo puede haber escrito OTRA
 * persona, y quien abre el archivo elige el separador: con «;», «pago;=1+1» se parte y la segunda parte queda como formula
 * aunque el renglon lleve comillas. Por eso se mira el comienzo del texto y tambien lo que sigue a cada separador posible.
 *
 * <p>Se recorre una sola vez, letra por letra: una expresion regular con estas vueltas es cuadratica ante un texto hostil.
 */
public final class TextoDePlanilla {

    /** Los que vienen marcados o se marcan seguido al importar, y los saltos de linea. */
    private static final String SEPARADORES = ";,|\t\r\n";
    /**
     * Tambien se pueden elegir, pero son parte de cualquier frase: despues de ellos, «+» y «-» solo cuentan si van pegados a lo
     * que sigue. Asi «pago =1+1» se marca y «Retiro - orden 1» queda como se escribio.
     *
     * <p>Limite conocido: si alguien importa eligiendo «:» como separador, «a:+ 1+1» queda sin marcar. LibreOffice lo lee como
     * texto; en Excel no se probo.
     */
    private static final String SEPARADORES_COMUNES = " :";

    private static final String MAS_O_MENOS = "+-\uFF0B\uFF0D";

    /** Los cuatro ultimos son los signos de ancho completo, que hay planillas que leen como los comunes. */
    private static final String SIGNOS = "=+-@\uFF1D\uFF0B\uFF0D\uFF20";
    /** Letras que se ven vacias y no son espacios para Unicode: los rellenos del coreano. */
    private static final String RELLENOS = "\u3164\u115F\u1160\uFFA0";

    private static final char TEXTO = '\'';

    private TextoDePlanilla() {}

    /** El texto con un apostrofo delante de cada signo que una planilla leeria como el comienzo de una formula. */
    public static String neutralizar(String valor) {
        if (valor.isEmpty()) {
            return valor;
        }
        var salida = new StringBuilder(valor.length() + 1);
        if ("\t\r\n".indexOf(valor.charAt(0)) >= 0) {
            salida.append(TEXTO);
        }
        boolean comienzo = true;
        boolean comienzoComun = false;
        for (int i = 0; i < valor.length(); ) {
            int c = valor.codePointAt(i);
            if (SEPARADORES.indexOf(c) >= 0) {
                comienzo = true;
            } else if (SEPARADORES_COMUNES.indexOf(c) >= 0) {
                comienzoComun = true;
            } else if (SIGNOS.indexOf(c) >= 0) {
                if (comienzo
                        || comienzoComun
                                && (!MAS_O_MENOS.contains(Character.toString(c)) || pegadoALoQueSigue(valor, i + 1))) {
                    // Pegada al signo y no antes de los invisibles: entre ellos puede haber otro separador.
                    salida.append(TEXTO);
                }
                comienzo = false;
                comienzoComun = false;
            } else if (!noSeVe(c)) {
                comienzo = false;
                comienzoComun = false;
            }
            salida.appendCodePoint(c);
            i += Character.charCount(c);
        }
        return salida.toString();
    }

    private static boolean pegadoALoQueSigue(String valor, int i) {
        return i < valor.length() && SEPARADORES_COMUNES.indexOf(valor.charAt(i)) < 0;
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
