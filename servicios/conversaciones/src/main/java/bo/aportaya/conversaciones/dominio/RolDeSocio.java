package bo.aportaya.conversaciones.dominio;

/**
 * Rol de un miembro del socio (D14). Los define la Ola 2 en publicidad; este servicio los conoce por la replica
 * {@code miembro_socio_chat} (ADR-070), nunca leyendo la base ajena.
 */
public enum RolDeSocio {
    ADMIN,
    VENTAS,
    ATENCION;

    /** VENTAS no ve los chats (D14, ambiguedad C1 del plan de la Ola 3). */
    public boolean atiendeChats() {
        return this == ADMIN || this == ATENCION;
    }
}
