package bo.aportaya.nucleofinanciero.infraestructura;

import bo.aportaya.nucleofinanciero.dominio.puertos.MonitoreoDeRetiros;
import java.math.BigDecimal;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * El monitoreo que rige hasta que Cumplimiento firme sus reglas (regla 97.5.4: los umbrales son parametros
 * regulatorios sin fuente en el repositorio). Una sola regla: el monto en o por encima de
 * {@code aportaya.retiro.monitoreo.monto-alto-desde} es una alerta {@code MONTO_ALTO}. Sin esa clave (el valor por
 * defecto) no hay umbral y nunca alerta: no se inventa un monto. La alerta no frena el retiro (F2.L4.M01).
 */
@Component
public class MonitoreoDeRetirosPorMonto implements MonitoreoDeRetiros {

    private final BigDecimal desde;

    /** Sin umbral: nunca alerta. */
    public MonitoreoDeRetirosPorMonto() {
        this.desde = null;
    }

    @Autowired
    public MonitoreoDeRetirosPorMonto(@Value("${aportaya.retiro.monitoreo.monto-alto-desde:}") String desde) {
        this.desde = desde == null || desde.isBlank() ? null : new BigDecimal(desde.trim());
    }

    @Override
    public Optional<Alerta> evaluar(Retiro retiro) {
        return desde != null && retiro.monto().monto().compareTo(desde) >= 0
                ? Optional.of(new Alerta(Alerta.MONTO_ALTO))
                : Optional.empty();
    }
}
