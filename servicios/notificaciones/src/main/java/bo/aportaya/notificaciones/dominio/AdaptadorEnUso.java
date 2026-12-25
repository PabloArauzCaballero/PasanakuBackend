package bo.aportaya.notificaciones.dominio;

/**
 * E6 · Qué pieza de software lleva de verdad los mensajes de un proveedor en ESTE proceso. Lo decide el entorno al
 * arrancar, no la fila de {@code proveedor_mensajeria}: por eso la pantalla lo muestra aparte de «activo».
 */
public enum AdaptadorEnUso {
    /** La bandeja de la app: no sale a ningún tercero. */
    BANDEJA_INTERNA(false),
    /** Acepta y deja constancia sin mandar nada: un envío figura ENVIADO aunque no salió. */
    SIMULADO(false),
    GMAIL_API(true),
    FCM(true),
    APNS(true),
    /** La fila pide un adaptador que este entorno no tiene conectado: ese envío se rechaza. */
    SIN_CONECTAR(false);

    private final boolean real;

    AdaptadorEnUso(boolean real) {
        this.real = real;
    }

    /** Sale de verdad hacia un tercero. */
    public boolean real() {
        return real;
    }
}
