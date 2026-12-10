package bo.aportaya.nucleofinanciero.dominio.puertos;

import bo.aportaya.plataforma.dominio.Dinero;
import java.util.Optional;
import java.util.UUID;

/**
 * El monitoreo de un retiro antes de que salga (H3.S5.M2): un retiro normal sale sin persona; uno con
 * alerta queda retenido en revision con su motivo a la vista. Que reglas disparan alerta (montos,
 * velocidad, destinos nuevos) las define Cumplimiento: son parametros regulatorios, no de este codigo.
 */
public interface MonitoreoDeRetiros {

    /** Lo que el monitoreo ve del retiro. Identificadores y el importe; nunca el numero de cuenta. */
    record Retiro(UUID cuentaBilleteraId, UUID instrumentoDestinoId, Dinero monto, boolean porEncimaDelUmbralDeMonto) {}

    /** Una alerta: el motivo es un codigo estable, el que la persona de Cumplimiento ve. */
    record Alerta(String motivo) {

        public static final String MONTO_ALTO = "MONTO_ALTO";
    }

    /** Vacio: el retiro sale sin intervencion humana. Con alerta: queda EN_REVISION con ese motivo. */
    Optional<Alerta> evaluar(Retiro retiro);
}
