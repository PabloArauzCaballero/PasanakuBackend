package bo.aportaya.nucleofinanciero.infraestructura;

import bo.aportaya.nucleofinanciero.dominio.puertos.MonitoreoDeRetiros;
import bo.aportaya.plataforma.dominio.Dinero;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * La regla de monitoreo de retiros que hoy hay cargada: un monto de alerta del ENTORNO. Es un valor PROVISIONAL sin
 * fuente de Cumplimiento (regla 97.5.4; se confirma con H3.S8.M7): el que ya regia como umbral de doble aprobacion
 * ({@code 5000.00}) pasa a ser el de la ALERTA. Sin valor cargado no hay regla de monto: el retiro sigue pasando por los
 * demas controles (segundo factor, cuenta verificada, enfriamiento, encaje y limites) y no se inventa un umbral.
 *
 * <p>Cuando Cumplimiento firme las reglas de {@code regla_monitoreo_lft}, esta clase se reemplaza por quien las lea.
 */
@Component
public class MonitoreoDeRetirosPorMonto implements MonitoreoDeRetiros {

    private final Optional<BigDecimal> montoDeAlerta;

    public MonitoreoDeRetirosPorMonto(@Value("${aportaya.retiro.monitoreo.monto-de-alerta:}") String montoDeAlerta) {
        this.montoDeAlerta = montoDeAlerta == null || montoDeAlerta.isBlank()
                ? Optional.empty()
                : Optional.of(new BigDecimal(montoDeAlerta.trim()));
    }

    @Override
    public Optional<Alerta> evaluar(UUID cuentaBilleteraId, Dinero monto) {
        return montoDeAlerta
                .filter(desde -> monto.monto().compareTo(desde) >= 0)
                .map(desde -> new Alerta(Alerta.ALERTA_DE_MONITOREO));
    }
}
