package bo.aportaya.nucleofinanciero.socios.dominio;

/**
 * Desde que lado llega el pedido sobre la cuenta del negocio: el portal del socio (se autoriza por publicidad, solo
 * ADMIN), el operador de backoffice con {@code PUBLICIDAD_ANUNCIANTES} (durante el KYB) o publicidad como servicio
 * (solo lectura, al aprobar el expediente). Lo decide el controlador por el permiso que la guardia ya valido.
 */
public enum QuienOpera {
    PORTAL,
    OPERADOR,
    SERVICIO
}
