package bo.aportaya.entregas.infraestructura;

import bo.aportaya.entregas.dominio.puertos.DeudaCubiertaPorElFondo;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * El adaptador por omision de {@link DeudaCubiertaPorElFondo}: <b>garantia todavia no expone la deuda de un cupo</b>
 * (no hay endpoint ni contrato), asi que no hay con quien preguntar y no se inventa una deuda. Declara «no debe nada» y
 * lo deja dicho en el log. Se reemplaza por el adaptador HTTP real cuando exista el contrato (regla 65: el doble
 * destraba el trabajo, no cierra el hito).
 */
@Component
public class DeudaDeGarantiaPendiente implements DeudaCubiertaPorElFondo {

    private static final Logger BITACORA = LoggerFactory.getLogger(DeudaDeGarantiaPendiente.class);

    @Override
    public Optional<List<Linea>> delCupo(UUID cupoId) {
        BITACORA.warn(
                "Deuda cubierta por el fondo: garantia no expone el contrato todavia; cupo={} sin deducciones", cupoId);
        return Optional.of(List.of());
    }
}
