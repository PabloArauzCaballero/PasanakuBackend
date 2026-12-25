package bo.aportaya.conversaciones.web.tiempo_real;

/** Donde y con que subprotocolo se abre el canal en vivo (tiempo-real-v1.md «Conexion»). */
public final class RutaDelSocket {

    /** La ruta dentro del servicio (Kong quita {@code /api/v1}, ADR-060). */
    public static final String RUTA = "/conversaciones/tiempo-real";

    /** La que ve el cliente, por Kong. */
    public static final String RUTA_PUBLICA = "/api/v1" + RUTA;

    public static final String SUBPROTOCOLO = "aportaya.chat.v1";

    private RutaDelSocket() {}
}
