package bo.aportaya.aportes.aplicacion;

import java.util.Optional;
import java.util.UUID;

/** De que persona es un participante. Lo sabe {@code grupos}; vacio es «no se pudo saber», nunca «no es de nadie». */
public interface TitularDeLaCuota {

    Optional<UUID> usuarioDe(UUID participanteId);
}
