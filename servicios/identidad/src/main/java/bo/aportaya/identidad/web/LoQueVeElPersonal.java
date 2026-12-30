package bo.aportaya.identidad.web;

import bo.aportaya.identidad.web.generado.modelo.ExpedienteDeMedida;
import java.util.Set;
import java.util.UUID;

/**
 * CU-134 · quien atiende en el mostrador ve que hay una medida, su causal, su etapa y sus plazos. Lo que se escribio de la
 * persona (motivo y fundamento) pide {@code PARTICIPANTES_MEDIDA_MOTIVO_LEER}. A la titular la vista ya le llega recortada.
 */
final class LoQueVeElPersonal {

    private LoQueVeElPersonal() {}

    static ExpedienteDeMedida segun(ExpedienteDeMedida e, UUID quienMira, Set<String> permisos) {
        if (e.getUsuarioId().equals(quienMira) || permisos.contains("PARTICIPANTES_MEDIDA_MOTIVO_LEER")) {
            return e;
        }
        e.getLineaDeTiempo().forEach(h -> h.setMotivo(null));
        return e.motivo(null).fundamentoDecision(null);
    }
}
