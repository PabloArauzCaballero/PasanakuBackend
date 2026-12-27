package bo.aportaya.identidad.dominio;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * CU-181 · lo que la persona lee al permitir los avisos comerciales. Puro.
 *
 * <p>El texto lo da el servidor y no la app: asi la constancia guarda la version y la huella de lo que se mostro de
 * verdad. Cambiar una palabra es una VERSION nueva: la anterior sigue explicando los permisos que se dieron con ella.
 */
public final class TextoDePermisoDeAvisos {

    public static final String VERSION = "1";

    public static final String TEXTO = "Quiero recibir en mi teléfono novedades y ofertas de AportaYa."
            + " Puedo dejar de recibirlas cuando quiera, desde esta misma pantalla."
            + " Los avisos de mi cuenta y de mi dinero no cambian.";

    public static final String HUELLA = huella();

    private TextoDePermisoDeAvisos() {}

    private static String huella() {
        try {
            var sha = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(sha.digest(TEXTO.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException imposible) {
            throw new IllegalStateException(imposible);
        }
    }
}
