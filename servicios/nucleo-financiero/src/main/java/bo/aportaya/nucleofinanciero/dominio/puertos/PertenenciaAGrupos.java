package bo.aportaya.nucleofinanciero.dominio.puertos;

import java.util.Optional;
import java.util.UUID;

/** Puerto: si una persona participa u organiza un grupo, o lo hizo. Lo sabe {@code grupos}. */
public interface PertenenciaAGrupos {

    /** Vacio: no se pudo saber. Quien pregunta NO lo toma por «no pertenece». */
    Optional<Boolean> pertenece(UUID grupoId, UUID usuarioId);
}
