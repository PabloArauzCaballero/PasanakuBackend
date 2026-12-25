package bo.aportaya.notificaciones.dominio;

/** Hasta donde puede entrar una persona a la app, segun {@code identidad.cuenta_restringida}. */
public enum AccesoDeLaCuenta {
    COMPLETO,
    /** Suspendida: entra a ver sus casos, defenderse y pagar, pero no a su bandeja. */
    RESTRINGIDO,
    /** Bloqueada por seguridad: no entra. No tiene como responder y su telefono puede estar en otras manos. */
    NINGUNO;

    /**
     * LA condicion: si guardar un aviso en la bandeja prueba que la persona se entero. Si algun dia la suspendida puede leer su
     * bandeja (basta permitir la ruta en la sesion restringida), se cambia solo aca: {@code this != NINGUNO}.
     */
    public boolean puedeAbrirSuBandeja() {
        return this == COMPLETO;
    }
}
