package bo.aportaya.plataforma.dominio;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Un texto escrito a mano, sin correos ni numeros que puedan ser de una persona: documento, cuenta o telefono. Lo usan
 * los que escriben la bitacora de eventos y quien la lee. Puro.
 *
 * <p>Ante la duda tapa: un numero suelto de cinco cifras o mas no se distingue de un carnet. Se conservan los
 * identificadores (UUID y huellas), las fechas y los importes con dos decimales, que son lo que hace util a la bitacora.
 * Los nombres y las direcciones NO se tapan: no hay forma de reconocerlos en un texto.
 */
public final class TextoSinDatosPersonales {

    public static final String TAPADO = "•••";

    /**
     * El correo se busca solo donde empieza una palabra o donde termino la pieza anterior: probar en cada
     * letra volvia cuadratico un texto largo sin arroba, y quien consume la cola se frenaba.
     */
    private static final Pattern PIEZAS = Pattern.compile(
            "(?:\\G|(?<![\\p{L}\\p{M}\\p{N}._%+-]))(?<correo>[\\p{L}\\p{M}\\p{N}._%+-]++@[\\p{L}\\p{M}\\p{N}-]++(?:\\.[\\p{L}\\p{M}\\p{N}-]++)++)"
                    + "|(?<id>[0-9a-fA-F]{8}(?:-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}\\b|\\b[0-9a-f]{40,}\\b)"
                    + "|(?<fecha>\\b(?:19|20)\\d{2}-(?:0[1-9]|1[0-2])-(?:0[1-9]|[12]\\d|3[01])"
                    + "(?:T[0-9:.]+(?:Z|[+-]\\d{2}:?\\d{2})?)?(?![0-9/.-]?\\d))"
                    + "|(?<importe>\\b(?:\\d{1,3}(?:\\.\\d{3})+,\\d{2}|\\d{1,3}(?:,\\d{3})+\\.\\d{2}|\\d+[.,]\\d{2})(?![\\s\\u00A0\\u202F./,-]{0,2}\\d))"
                    + "|(?<numero>\\+?\\d(?:[\\s\\u00A0\\u202F./,-]{0,2}+\\d){4,}+(?:-?[0-9A-Z]{1,2}\\b)?)");

    private TextoSinDatosPersonales() {}

    public static String de(String texto) {
        if (texto == null || texto.isEmpty()) {
            return texto;
        }
        Matcher m = PIEZAS.matcher(texto);
        StringBuilder limpio = new StringBuilder();
        while (m.find()) {
            boolean tapa = m.group("correo") != null || m.group("numero") != null;
            m.appendReplacement(limpio, Matcher.quoteReplacement(tapa ? TAPADO : m.group()));
        }
        return m.appendTail(limpio).toString();
    }
}
