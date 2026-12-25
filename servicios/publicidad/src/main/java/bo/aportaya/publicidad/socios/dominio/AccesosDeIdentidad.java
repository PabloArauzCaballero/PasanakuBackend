package bo.aportaya.publicidad.socios.dominio;

import java.util.UUID;

/**
 * Puerto hacia identidad para los usuarios del socio (CU-145): {@code invitarUsuarioDeSocio} (crea o reusa la cuenta y
 * manda la invitacion; idempotente por la MISMA clave) y {@code revocarAccesoDeSocio} (al revocar el ultimo vinculo).
 * El correo viaja en el cuerpo y no se guarda en publicidad. NO_DISPONIBLE = no respondio (falla cerrado: 503).
 */
public interface AccesosDeIdentidad {

    enum Desenlace {
        HECHO,
        RECHAZADO,
        NO_DISPONIBLE
    }

    /** {@code codigo} es el AP-… del rechazo de identidad (p. ej. AP-CU145-07 correo de personal interno). */
    record Invitacion(Desenlace desenlace, UUID usuarioId, String codigo) {
        public static Invitacion hecha(UUID usuarioId) {
            return new Invitacion(Desenlace.HECHO, usuarioId, null);
        }

        public static Invitacion rechazada(String codigo) {
            return new Invitacion(Desenlace.RECHAZADO, null, codigo);
        }

        public static Invitacion noDisponible() {
            return new Invitacion(Desenlace.NO_DISPONIBLE, null, null);
        }
    }

    Invitacion invitar(String correo, String nombre, UUID socioId, String clave);

    /** true si identidad confirmo (204, o 404: el usuario ya no existe); false si no respondio. */
    boolean revocar(UUID usuarioId, String clave);
}
