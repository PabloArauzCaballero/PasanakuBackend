package bo.aportaya.publicidad.socios.dominio;

import java.util.UUID;

/**
 * Puerto hacia {@code identidad.consultarNivelKyc} (CU-143 paso 3). Devuelve el nivel tal cual, o que no se pudo saber
 * (red, timeout, circuito abierto, 5xx, cuerpo fuera de forma: falla CERRADO), o que la persona no existe (404).
 */
public interface KycDeIdentidad {

    enum Desenlace {
        LEIDO,
        INEXISTENTE,
        NO_DISPONIBLE
    }

    record Nivel(Desenlace desenlace, String nivel) {
        public static Nivel leido(String nivel) {
            return new Nivel(Desenlace.LEIDO, nivel);
        }

        public static Nivel inexistente() {
            return new Nivel(Desenlace.INEXISTENTE, null);
        }

        public static Nivel noDisponible() {
            return new Nivel(Desenlace.NO_DISPONIBLE, null);
        }
    }

    Nivel nivelDe(UUID usuarioId);
}
