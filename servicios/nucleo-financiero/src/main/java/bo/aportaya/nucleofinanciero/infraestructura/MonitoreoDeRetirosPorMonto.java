package bo.aportaya.nucleofinanciero.infraestructura;

import bo.aportaya.nucleofinanciero.dominio.puertos.MonitoreoDeRetiros;
import java.util.Optional;
import org.springframework.stereotype.Component;

/**
 * El monitoreo que rige hasta que Cumplimiento firme sus reglas (regla 97.5.4: los umbrales son parametros
 * regulatorios sin fuente en el repositorio). Una sola regla, la que ya existia: el monto por encima del umbral
 * configurado ({@code aportaya.retiro.doble-aprobacion-desde}) es una alerta con motivo {@code MONTO_ALTO}. El
 * umbral deja de ser el disparador directo y pasa a ser UNA regla de esta pieza, reemplazable por otra.
 */
@Component
public class MonitoreoDeRetirosPorMonto implements MonitoreoDeRetiros {

    @Override
    public Optional<Alerta> evaluar(Retiro retiro) {
        return retiro.porEncimaDelUmbralDeMonto() ? Optional.of(new Alerta(Alerta.MONTO_ALTO)) : Optional.empty();
    }
}
