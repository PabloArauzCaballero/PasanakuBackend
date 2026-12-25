package bo.aportaya.publicidad.dominio;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Que se responde como {@code imagenUrl} y que objetos del almacen se pueden servir. {@code pieza_creativa.url_recurso}
 * guarda una URL https (CU-112) o la clave de un objeto propio; la clave nunca sale: sale la ruta por id de pieza.
 *
 * <p>Solo se sirven fotos de producto y de demostracion. El mismo almacen guarda los documentos del expediente, y
 * {@code urlRecurso} de CU-112 es texto libre: sin esta lista, una pieza que nombrara un documento lo publicaria.
 */
public final class ImagenDeLaTienda {

    public static final String RUTA = "/api/v1/publicidad/imagenes/";
    private static final String UUID_TEXTO = "[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}";
    private static final Pattern SERVIBLE =
            Pattern.compile("^(?:socios/" + UUID_TEXTO + "/productos/" + UUID_TEXTO + "|demo/[a-z0-9-]{1,60})$");

    private ImagenDeLaTienda() {}

    public static boolean servible(String recurso) {
        return recurso != null && SERVIBLE.matcher(recurso).matches();
    }

    /** La URL de la imagen, o null si la pieza no tiene una. {@code v} cambia con el archivo: renueva la cache. */
    public static String url(UUID piezaId, String recurso) {
        if (recurso == null) {
            return null;
        }
        if (servible(recurso)) {
            return RUTA + piezaId + "?v=" + version(recurso);
        }
        return recurso.startsWith("https://") ? recurso : null;
    }

    private static String version(String recurso) {
        try {
            var resumen = MessageDigest.getInstance("SHA-256").digest(recurso.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(resumen, 0, 4);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 es obligatorio en toda JVM", e);
        }
    }
}
