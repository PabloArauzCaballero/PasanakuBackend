package bo.aportaya.nucleofinanciero.dominio;

import java.util.regex.Pattern;

/**
 * El texto de un movimiento como lo lee la persona: sin los identificadores internos que el libro guarda para rastrear. El libro no
 * se toca (regla 91.1.3); se limpia al mostrar, y asi tambien se leen bien los que ya estaban.
 */
public final class TextoDelMovimiento {

    private static final String ID = "[0-9a-fA-F]{8}(?:-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}";

    /** «, pago ID», « del pago ID», «, orden ID»: la palabra que lo anuncia sobra con el. */
    private static final Pattern ANUNCIADO =
            Pattern.compile("[,(]?\\s*(?:\\b(?:del|de la)\\s+)?\\b(?:pago|orden|evento)\\s+" + ID + "\\)?");

    private static final Pattern SUELTO = Pattern.compile("\\s*" + ID);

    private TextoDelMovimiento() {}

    public static String legible(String glosa) {
        if (glosa == null) {
            return null;
        }
        String sin = SUELTO.matcher(ANUNCIADO.matcher(glosa).replaceAll(""))
                .replaceAll("")
                .strip();
        return sin.isEmpty() ? "Movimiento" : sin;
    }
}
