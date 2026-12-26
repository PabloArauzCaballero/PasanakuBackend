package bo.aportaya.transparencia.dominio.puertos;

import java.time.OffsetDateTime;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** CU-72 · Cuantos hechos sellables tiene cada grupo segun el mayor. Vacio = no se pudo saber, nunca «no hay ninguno». */
@FunctionalInterface
public interface ConteoDeHechos {

    /** Una pagina, por grupo ascendente a partir de {@code despuesDe}; con menos de {@code limite} grupos es la ultima. */
    Optional<Map<UUID, Integer>> pagina(OffsetDateTime antesDe, Optional<UUID> despuesDe, int limite);
}
