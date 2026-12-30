package bo.aportaya.cumplimiento.dominio;

import java.util.Locale;

/**
 * Cuatro asteriscos y los cuatro ultimos caracteres del seudonimo (el patron de {@code CuentaEnmascarada} de entregas).
 * Distingue titulares sin identificar a ninguno: el nombre y el documento ni siquiera viven en este servicio.
 */
public final class Seudonimo {

    private Seudonimo() {}

    public static String enmascarar(String seudonimo) {
        String limpio = seudonimo.replace("-", "").toLowerCase(Locale.ROOT);
        return "****" + limpio.substring(limpio.length() - 4);
    }
}
