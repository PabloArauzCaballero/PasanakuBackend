package bo.aportaya.aportes.aplicacion;

import java.util.Optional;
import java.util.UUID;

/**
 * El caso desde el que se pidio un reembolso (R-BIL-58). El reclamo es de {@code cumplimiento} y el ticket de
 * {@code conversaciones}: cada uno contesta por el suyo (regla 98.1.1).
 */
public interface CasoDeOrigen {

    /** @return si el caso es de esa persona; vacio si su dueño no contesto. Un caso inexistente es {@code false}. */
    Optional<Boolean> esDe(Origen origen, UUID usuarioId);

    record Origen(String clase, UUID id) {}
}
