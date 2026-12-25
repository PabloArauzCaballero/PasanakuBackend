package bo.aportaya.identidad.socios.dominio;

import java.time.OffsetDateTime;
import java.util.UUID;

/** CU-143, CU-145 (E7) · la persona detras del usuario de un socio. El correo ya viene enmascarado (regla 90.1.8). */
public record PersonaDeSocio(
        UUID usuarioId,
        String nombres,
        String apellidos,
        String correoEnmascarado,
        String nivelKyc,
        EstadoDeAcceso acceso,
        OffsetDateTime invitacionVenceEn,
        boolean personalInterno) {

    public enum EstadoDeAcceso {
        INVITACION_PENDIENTE,
        INVITACION_VENCIDA,
        ACTIVO,
        SIN_ACCESO
    }

    @Override
    public String toString() {
        return "PersonaDeSocio[" + usuarioId + "]";
    }
}
