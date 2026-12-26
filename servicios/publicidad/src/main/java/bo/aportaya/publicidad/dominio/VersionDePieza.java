package bo.aportaya.publicidad.dominio;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * CU-112 · la huella de lo que se ve de una pieza: titulo, texto y recurso. Quien modera la recibe con la pieza y la devuelve
 * con su decision; si no es la misma, el contenido cambio despues de que lo leyo. Cada imagen subida tiene su propia clave,
 * asi que cambiar la imagen cambia la huella.
 */
public final class VersionDePieza {

    private VersionDePieza() {}

    public static String de(String titulo, String texto, String urlRecurso, String tipoRecurso) {
        var todo = new StringBuilder();
        for (String parte : new String[] {titulo, texto, urlRecurso, tipoRecurso}) {
            // Con el largo adelante: mover una palabra del titulo al texto no puede dar la misma huella.
            todo.append(parte == null ? -1 : parte.length()).append(':').append(parte == null ? "" : parte);
        }
        try {
            byte[] huella =
                    MessageDigest.getInstance("SHA-256").digest(todo.toString().getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(huella);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("Java siempre trae SHA-256", e);
        }
    }
}
