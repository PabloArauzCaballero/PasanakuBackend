package bo.aportaya.garantia.dominio.puertos;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

/**
 * El nivel de puntualidad de una persona en un instante, tal como lo afirma {@code transparencia} (dueno del puntaje,
 * regla 98.1: garantia no lee su base). Contrato que garantia consume, no su implementacion (regla 65): hoy se cierra
 * contra un doble en tres niveles; contra el servicio real queda pendiente de verificar cuando exista la operacion.
 *
 * <p>Vacio significa «no se pudo saber»: quien lo usa falla cerrado, nunca asume un nivel por defecto (el porcentaje
 * del fondo es dinero de una persona).
 */
public interface NivelDelParticipante {

    /** El codigo de nivel vigente en {@code instante}, o vacio si el servicio no contesta o no hay historial. */
    Optional<String> nivelAl(UUID usuarioId, OffsetDateTime instante);
}
