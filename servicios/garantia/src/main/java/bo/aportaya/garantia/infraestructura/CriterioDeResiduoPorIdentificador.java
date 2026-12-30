package bo.aportaya.garantia.infraestructura;

import bo.aportaya.garantia.dominio.puertos.CriterioDeResiduo;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.TreeSet;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * El centavo que sobra va por el identificador del participante, el mismo orden que ya usa el reparto de los recargos
 * sobrantes ({@code SobranteDeRecargos}). PROVISORIO: el ADR menciona nivel de puntualidad y orden del sorteo; si el
 * dueño los quiere, se cambia este adaptador.
 */
@Component
@ConditionalOnProperty(name = "aportaya.modelo-a.habilitado", havingValue = "true")
public class CriterioDeResiduoPorIdentificador implements CriterioDeResiduo {

    @Override
    public Optional<Map<UUID, Criterio>> de(UUID grupoId, Collection<UUID> participantes) {
        var criterios = new LinkedHashMap<UUID, Criterio>();
        for (UUID participante : new TreeSet<>(participantes)) {
            criterios.put(participante, new Criterio(0, criterios.size()));
        }
        return Optional.of(criterios);
    }
}
