package bo.aportaya.nucleofinanciero.infraestructura;

import java.util.Optional;
import java.util.UUID;

/** De quién y de qué es una clave: lo mismo que mira el índice único de esa tabla (R-BIL-06). */
public record AlcanceDeClave(String recurso, String dueno, String clave) {

    private static final String RETIRO = "orden_retiro";
    private static final String TRANSACCION = "transaccion_billetera";
    private static final UUID CENTINELA_SIN_USUARIO = UUID.fromString("00000000-0000-0000-0000-000000000000");

    public static AlcanceDeClave deRetiro(UUID cuentaId, String clave) {
        return new AlcanceDeClave(RETIRO, cuentaId.toString(), clave);
    }

    public static AlcanceDeClave deTransaccion(Optional<UUID> iniciadaPor, String origenTipo, String clave) {
        return new AlcanceDeClave(TRANSACCION, iniciadaPor.orElse(CENTINELA_SIN_USUARIO) + "|" + origenTipo, clave);
    }

    /** Las partes del candado, como siempre: dos versiones del servicio a la vez tienen que tomar el mismo. */
    String[] partes() {
        int corte = dueno.indexOf('|');
        return corte < 0
                ? new String[] {dueno, clave}
                : new String[] {dueno.substring(0, corte), dueno.substring(corte + 1), clave};
    }
}
