package bo.aportaya.notificaciones.web;

import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeDominio;
import java.util.UUID;
import org.springframework.security.access.AccessDeniedException;

/**
 * De quien es el tope de consultas de supresion. Si pregunta {@code grupos} con su identidad de servicio, es de la persona
 * que invita: con un tope comun, una sola dejaria sin invitar a todas las demas.
 */
final class QuienPregunta {

    private QuienPregunta() {}

    static UUID por(ContextoSesion ctx, UUID quienInvita) {
        if ("SERVICIO_GRUPOS".equals(ctx.rol())) {
            if (quienInvita == null) {
                throw new ErrorDeDominio("Falta decir quien invita.");
            }
            return quienInvita;
        }
        if (quienInvita != null) {
            throw new AccessDeniedException("Solo el servicio de grupos pregunta a nombre de otra persona");
        }
        return ctx.usuarioId();
    }
}
