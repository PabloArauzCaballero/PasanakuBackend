package bo.aportaya.nucleofinanciero.dominio.puertos;

import bo.aportaya.plataforma.dominio.Dinero;
import java.util.UUID;

/**
 * H3.S5.M2 · El monitoreo de un retiro ANTES de que salga (UIF/LFT). Un retiro normal sale sin persona; uno con alerta
 * queda retenido en revision con su motivo visible, y solo las alertas llegan a una persona (ADR-049 reemplazada).
 *
 * <p>Los umbrales y las reglas son parametros regulatorios sin fuente confirmada (regla 97.5.4): no viven aca. Una
 * implementacion que no pueda decidir lanza una excepcion; quien llama la trata como {@code MONITOREO_NO_DISPONIBLE} y
 * RETIENE el retiro (falla cerrado: nunca se supone que no hay alerta).
 */
@FunctionalInterface
public interface MonitoreoDeRetiros {

    /** @return vacio = sin alerta, el retiro sale solo; presente = el retiro queda retenido por esa alerta */
    java.util.Optional<Alerta> evaluar(UUID cuentaBilleteraId, Dinero monto);

    /** El motivo es un codigo cerrado (el del CHECK de {@code orden_retiro.motivo_retencion}), nunca texto libre. */
    record Alerta(String motivo) {

        public static final String ALERTA_DE_MONITOREO = "ALERTA_DE_MONITOREO";
        public static final String MONITOREO_NO_DISPONIBLE = "MONITOREO_NO_DISPONIBLE";
    }
}
