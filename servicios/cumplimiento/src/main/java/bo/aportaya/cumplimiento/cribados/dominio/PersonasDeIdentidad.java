package bo.aportaya.cumplimiento.cribados.dominio;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Puerto: nombre y fecha de nacimiento de las personas, de {@code identidad}, su dueno. Se leen para comparar y no se
 * guardan (regla 98.1.1). Si identidad no contesta lanza {@link FuentesDelCribado.NoDisponible}: nadie queda por limpio.
 */
public interface PersonasDeIdentidad {

    record Persona(UUID usuarioId, String nombreCompleto, Optional<LocalDate> nacimiento) {
        @Override
        public String toString() {
            return "Persona[" + usuarioId + "]";
        }
    }

    /** {@code false}: en este ambiente no hay con que preguntarle a identidad. */
    default boolean configurada() {
        return true;
    }

    /** Ordenadas por identificador, a partir del siguiente a {@code ultimo}; menos de {@code limite} es la ultima pagina. */
    List<Persona> despuesDe(Optional<UUID> ultimo, int limite);

    /** Las que existen de esas; una sin cuenta no aparece. */
    List<Persona> de(Collection<UUID> usuarioIds);
}
