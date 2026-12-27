package bo.aportaya.auditoria.aplicacion;

import java.math.BigDecimal;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * El p de la regla del p % (ADR-098): cuanto tienen que aportar los demas, en porcentaje de quien mas puso, para mostrar un
 * importe a las areas. El valor de produccion no va en el repositorio, que es publico: conocerlo afina la estimacion.
 */
@Component
public record MargenMinimo(@Value("${aportaya.indicadores.margen-minimo}") BigDecimal porcentaje) {

    public MargenMinimo {
        if (porcentaje == null || porcentaje.signum() <= 0) {
            throw new IllegalArgumentException("aportaya.indicadores.margen-minimo tiene que ser mayor que cero");
        }
    }
}
