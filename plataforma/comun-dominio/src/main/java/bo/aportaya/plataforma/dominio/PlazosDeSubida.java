package bo.aportaya.plataforma.dominio;

import java.time.Duration;

/**
 * Cuanto puede tardar una subida (condicion 127). Esperar lugar mas guardar tiene que terminar bastante antes de que la app
 * (12 s) o la puerta de entrada (15 s) corten: si no, la persona no ve la respuesta. Lo compara {@code PlazosDeSubidaTest}.
 */
public final class PlazosDeSubida {

    /** Lo que un archivo ya recibido espera su lugar en memoria. */
    public static final Duration ESPERA_DE_LUGAR = Duration.ofSeconds(4);

    /** Lo que tarda, como mucho, abrir la conexion con el almacen. */
    public static final Duration CONEXION = Duration.ofSeconds(2);

    /** Lo que tarda, como mucho, un pedido entero de guardado. */
    public static final Duration GUARDADO = Duration.ofSeconds(5);

    private PlazosDeSubida() {}
}
