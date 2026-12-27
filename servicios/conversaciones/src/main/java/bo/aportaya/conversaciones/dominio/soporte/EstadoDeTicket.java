package bo.aportaya.conversaciones.dominio.soporte;

import java.util.Set;

/** Los estados de un ticket y a cual puede pasar cada uno por decision del operador (CU-161, R-TKT-02). */
public enum EstadoDeTicket {
    ABIERTO,
    EN_ATENCION,
    ESPERANDO_PERSONA,
    RESUELTO,
    CERRADO;

    /** Lo que admite {@code cambiarEstadoDeTicket}. ABIERTO solo sale por la toma; CERRADO no sale. */
    public boolean admite(EstadoDeTicket destino) {
        return switch (this) {
            case ABIERTO, CERRADO -> false;
            case EN_ATENCION -> Set.of(ESPERANDO_PERSONA, RESUELTO).contains(destino);
            case ESPERANDO_PERSONA -> Set.of(EN_ATENCION, RESUELTO).contains(destino);
            case RESUELTO -> Set.of(EN_ATENCION, CERRADO).contains(destino);
        };
    }

    /** Corre el plazo de resolucion. */
    public boolean conPlazoVivo() {
        return this == ABIERTO || this == EN_ATENCION;
    }
}
