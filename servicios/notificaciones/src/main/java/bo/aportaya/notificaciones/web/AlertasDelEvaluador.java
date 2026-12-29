package bo.aportaya.notificaciones.web;

import bo.aportaya.notificaciones.web.generado.modelo.EntradaAvisoInterno;
import java.util.Set;
import org.springframework.security.access.AccessDeniedException;

/**
 * E6 · Quien solo trae {@code ALARMA_EMITIR} (el evaluador de alarmas) deja alertas para un rol, con un enlace interno, y
 * nada más. Sin esto, su credencial robada serviría para mandarle a una persona un aviso cualquiera con un enlace.
 */
final class AlertasDelEvaluador {

    private AlertasDelEvaluador() {}

    static void exigir(EntradaAvisoInterno entrada, Set<String> roles) {
        if (roles.contains("AVISO_INTERNO_EMITIR")) {
            return;
        }
        boolean esAlertaDeRol = entrada.getTipo() == EntradaAvisoInterno.TipoEnum.ALERTA
                && entrada.getUsuarioId() == null
                && entrada.getRolDestinatario() != null;
        boolean enlaceInterno =
                entrada.getEnlace() == null || entrada.getEnlace().matches("/[a-z][a-z0-9/-]*");
        if (!esAlertaDeRol || !enlaceInterno) {
            throw new AccessDeniedException("ALARMA_EMITIR solo deja alertas para un rol");
        }
    }
}
