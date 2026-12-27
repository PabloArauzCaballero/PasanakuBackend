package bo.aportaya.publicidad.enlaces.dominio;

import java.util.Locale;
import java.util.regex.Pattern;

/** Que se cuenta de una apertura (CU-187): de que, de que tipo y si parece un robot. Nada de quien. */
public record Apertura(String recursoTipo, java.util.UUID recursoId, String tipo, boolean robot) {

    public static final String ENLACE = "ENLACE";
    public static final String PAGINA = "PAGINA";
    public static final String CLIC = "CLIC";
    public static final String ESCANEO = "ESCANEO";
    public static final String VISTA = "VISTA";

    private static final Pattern ROBOT = Pattern.compile(
            "bot|crawl|spider|slurp|preview|facebookexternalhit|whatsapp|curl|wget|python-requests|headless|monitor|scanner");

    /** El agente se mira y se descarta: solo queda el si o no. Un HEAD nunca es una persona abriendo. */
    public static boolean pareceRobot(String metodo, String agente) {
        return "HEAD".equals(metodo)
                || agente == null
                || agente.isBlank()
                || ROBOT.matcher(agente.toLowerCase(Locale.ROOT)).find();
    }
}
