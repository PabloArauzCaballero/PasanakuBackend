package bo.aportaya.publicidad.socios.dominio;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Puerto hacia identidad para las personas del socio (CU-143, CU-145): invitar, reenviar, revocar, buscar por correo y
 * consultar el estado de su acceso. El correo viaja en el cuerpo y no se guarda en publicidad. Sin respuesta, falla cerrado.
 */
public interface AccesosDeIdentidad {

    enum Desenlace {
        HECHO,
        RECHAZADO,
        NO_DISPONIBLE
    }

    /** Lo que hace falta para invitar; telefono y nacimiento solo si el correo no tiene cuenta. */
    record Invitado(String correo, String nombre, String telefono, LocalDate fechaNacimiento) {
        @Override
        public String toString() {
            return "Invitado[REDACTADO]";
        }
    }

    /**
     * {@code codigo} es el AP-… del rechazo de identidad (p. ej. AP-CU145-07 correo de personal interno).
     * {@code enviada = false}: la persona ya entraba con su clave y su segundo factor; no recibe credencial nueva.
     */
    record Invitacion(Desenlace desenlace, UUID usuarioId, boolean enviada, String codigo) {
        public static Invitacion hecha(UUID usuarioId, boolean enviada) {
            return new Invitacion(Desenlace.HECHO, usuarioId, enviada, null);
        }

        public static Invitacion rechazada(String codigo) {
            return new Invitacion(Desenlace.RECHAZADO, null, false, codigo);
        }

        public static Invitacion noDisponible() {
            return new Invitacion(Desenlace.NO_DISPONIBLE, null, false, null);
        }
    }

    enum EstadoDeAcceso {
        INVITACION_PENDIENTE,
        INVITACION_VENCIDA,
        ACTIVO,
        SIN_ACCESO
    }

    record Persona(
            UUID usuarioId,
            String nombres,
            String apellidos,
            String correoEnmascarado,
            String nivelKyc,
            EstadoDeAcceso acceso,
            OffsetDateTime invitacionVenceEn,
            boolean personalInterno) {

        /** «Maria Fernanda», «Quispe Rojas» → «Maria Q.»: lo minimo para reconocer a alguien (regla 90.1.8). */
        public String nombreCorto() {
            String pila = nombres.trim().split("\\s+")[0];
            String apellido = apellidos.trim();
            return apellido.isEmpty() ? pila : pila + " " + apellido.charAt(0) + ".";
        }

        public String nombreCompleto() {
            return (nombres.trim() + " " + apellidos.trim()).trim();
        }

        @Override
        public String toString() {
            return "Persona[" + usuarioId + "]";
        }
    }

    Invitacion invitar(Invitado invitado, UUID socioId, String clave);

    /** RECHAZADO con codigo nulo: identidad no conoce a esa persona. */
    Invitacion reenviar(UUID usuarioId, String clave);

    /** Da acceso a quien ya estaba vinculada; RECHAZADO con codigo nulo: identidad no conoce a esa persona. */
    Invitacion habilitar(UUID usuarioId, String clave);

    /** true si identidad confirmo (204, o 404: el usuario ya no existe); false si no respondio. */
    boolean revocar(UUID usuarioId, String clave);

    /** Las que existen de las pedidas; vacio = identidad no respondio (no es «no existen»). */
    Optional<List<Persona>> consultar(Collection<UUID> usuarioIds);

    /** El resultado de buscar un correo: HECHO con la persona, RECHAZADO = nadie lo tiene, NO_DISPONIBLE. */
    record Busqueda(Desenlace desenlace, Persona persona) {}

    Busqueda buscar(String correo);
}
