package bo.aportaya.transparencia.dominio.puertos;

import bo.aportaya.transparencia.dominio.RachaDePuntualidad.Periodo;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Los periodos de cada participante en un ciclo, con su puntualidad ya resuelta (a tiempo, atraso en proceso o atraso
 * firme). Lo saben el mayor y el expediente de incumplimiento, que son de otros dueños: este puerto es lo que
 * {@code transparencia} necesita de ellos, no como lo calculan.
 */
public interface PeriodosDelCiclo {

    /** Vacio si el dueño no pudo responder: no se otorga nada con datos que no se pudieron leer. */
    Optional<Ciclo> de(UUID grupoId, int ciclo);

    record Ciclo(boolean cerrado, Map<UUID, List<Periodo>> periodosPorPersona) {}
}
