package bo.aportaya.identidad.web;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.util.UUID;
import org.springframework.security.access.AccessDeniedException;

/**
 * A nombre de quien se emite o se revoca una invitacion (CU-69). {@code grupos} llama con su identidad de servicio despues de
 * comprobar que la persona administra ese grupo, y dice quien es: la invitacion, su tope diario y el rastro son de la
 * persona, no del servicio. Nadie mas puede decir que actua por otra persona.
 */
final class EmisorDeInvitacion {

    static final String SERVICIO = "SERVICIO_GRUPOS";

    private EmisorDeInvitacion() {}

    static boolean loPideGrupos(ContextoSesion ctx) {
        return SERVICIO.equals(ctx.rol());
    }

    static ContextoSesion de(ContextoSesion ctx, UUID emisorId) {
        if (loPideGrupos(ctx)) {
            if (emisorId == null) {
                throw new ErrorDeNegocio(CodigoError.de(69, 5), "Falta decir quien invita.");
            }
            return ContextoSesion.de(emisorId, ctx.rol(), ctx.traza());
        }
        if (emisorId != null) {
            throw new AccessDeniedException("Solo el servicio de grupos actua a nombre de otra persona");
        }
        return ctx;
    }
}
