package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.aplicacion.CU135GobernarRoles.Solicitud;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Una solicitud como la ve quien la tiene que resolver: quien la pide, quienes reciben los permisos si se aprueba y cuales
 * son de riesgo alto (ADR-095).
 *
 * @param recibirian en ASIGNAR, la persona; en EDITAR, quienes tenian el rol al pedirla. Si esa lista cambia, no se aprueba
 * @param afectado en REVOCAR y REVISAR, a quien se le quita el rol o se le suspendio la cuenta
 * @param sinOtroSuperusuario fuera de esa persona, no hay ningun superusuario que pueda entrar
 * @param permisosDeRiesgo los ALTO o CRITICO que alguien pasaria a tener: en EDITAR, solo los que se suman
 */
public record SolicitudPendiente(
        Solicitud solicitud,
        Persona pidio,
        List<Persona> recibirian,
        Set<String> permisosDeRiesgo,
        OffsetDateTime venceEn,
        Optional<Persona> afectado,
        boolean sinOtroSuperusuario) {

    /** El nombre va vacio si la persona ya no es personal activo. */
    public record Persona(UUID id, String nombre) {}
}
