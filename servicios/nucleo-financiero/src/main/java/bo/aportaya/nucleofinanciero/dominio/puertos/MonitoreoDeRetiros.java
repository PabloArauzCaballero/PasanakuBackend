package bo.aportaya.nucleofinanciero.dominio.puertos;

import bo.aportaya.plataforma.dominio.Dinero;
import java.util.Optional;
import java.util.UUID;

/**
 * El monitoreo de un retiro antes de que salga (H3.S5.M2): una alerta deja su motivo en la orden
 * (visible para Cumplimiento) pero no la frena: desde F2.L4.M01 no hay aprobacion humana que la libere. Que reglas disparan alerta (montos,
 * velocidad, destinos nuevos) las define Cumplimiento: son parametros regulatorios, no de este codigo.
 */
public interface MonitoreoDeRetiros {

    /** Lo que el monitoreo ve del retiro. Identificadores y el importe; nunca el numero de cuenta. */
    record Retiro(UUID cuentaBilleteraId, UUID instrumentoDestinoId, Dinero monto) {}

    /** Una alerta: el motivo es un codigo estable, el que la persona de Cumplimiento ve. */
    record Alerta(String motivo) {

        public static final String MONTO_ALTO = "MONTO_ALTO";
    }

    /** Vacio: sin alerta. Con alerta: el motivo queda en {@code orden_retiro.motivo_retencion}; el retiro sigue AUTORIZADA. */
    Optional<Alerta> evaluar(Retiro retiro);
}
