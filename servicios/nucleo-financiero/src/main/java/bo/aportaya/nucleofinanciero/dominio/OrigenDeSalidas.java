package bo.aportaya.nucleofinanciero.dominio;

/**
 * Que servicio decide si de una persona puede salir dinero (condicion 125). Cada uno manda su propio total, sin la causa; puede si
 * ninguno lo impide.
 */
public enum OrigenDeSalidas {
    CUMPLIMIENTO,
    IDENTIDAD;

    public static OrigenDeSalidas delTopico(String topico) {
        for (OrigenDeSalidas origen : values()) {
            if (origen.topico().equals(topico)) {
                return origen;
            }
        }
        throw new IllegalArgumentException("Topico sin origen de salidas: " + topico);
    }

    private String topico() {
        return "aportaya." + name().toLowerCase(java.util.Locale.ROOT) + ".salidas_actualizadas";
    }
}
