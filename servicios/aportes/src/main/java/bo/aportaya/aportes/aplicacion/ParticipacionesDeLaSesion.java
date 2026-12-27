package bo.aportaya.aportes.aplicacion;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** En que participaciones esta la persona de la sesion. Lo sabe {@code grupos}; quien pregunta sale del token, no de un dato. */
public interface ParticipacionesDeLaSesion {

    /** @return vacio si no se pudo saber; una lista vacia es que no esta en ningun grupo. */
    Optional<List<UUID>> consultar();
}
