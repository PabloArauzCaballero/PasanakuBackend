package bo.aportaya.plataforma.web;

import jakarta.validation.ConstraintViolationException;
import java.time.OffsetDateTime;
import java.util.Set;
import java.util.UUID;

/**
 * El cursor (fecha, id) que llega en la consulta: van los dos o ninguno. Uno a medias es entrada mal formada (400
 * AP-VAL-02): seguir con la mitad repetiria o saltearia filas sin avisar.
 */
public record CursorDePagina(OffsetDateTime fecha, UUID id) {

    public CursorDePagina {
        if ((fecha == null) != (id == null)) {
            throw new ConstraintViolationException("cursor a medias", Set.of());
        }
    }
}
