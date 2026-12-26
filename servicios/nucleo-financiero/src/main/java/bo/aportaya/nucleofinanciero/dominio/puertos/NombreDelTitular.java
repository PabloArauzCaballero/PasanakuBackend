package bo.aportaya.nucleofinanciero.dominio.puertos;

import java.util.Optional;
import java.util.UUID;

/** El nombre de una persona, que es de identidad. */
public interface NombreDelTitular {

    /** Vacio si no se pudo saber, sea cual sea el motivo: quien pregunta no sigue sin el. */
    Optional<String> de(UUID usuarioId);
}
