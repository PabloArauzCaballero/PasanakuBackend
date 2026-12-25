package bo.aportaya.nucleofinanciero.dominio.puertos;

import java.util.Optional;
import java.util.UUID;

/**
 * El unico lugar que conoce el formato del aviso de la pasarela. Solo dice de que orden habla: el importe y el estado que traiga no
 * se usan, porque quien confirma es el banco cuando se le pregunta.
 */
public interface LectorDeAvisoDeRecarga {

    /** Vacio si el cuerpo no se puede leer. */
    Optional<UUID> ordenDe(String cuerpoCrudo);
}
