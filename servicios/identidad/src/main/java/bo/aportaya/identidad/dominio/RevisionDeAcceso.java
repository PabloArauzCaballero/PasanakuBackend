package bo.aportaya.identidad.dominio;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

/** CU-08 · la constancia de que alguien miro los accesos: quien, cuando y cuantos habia. Se escribe una vez. */
public record RevisionDeAcceso(
        UUID id,
        UUID revisadaPor,
        Optional<String> revisadaPorNombre,
        OffsetDateTime revisadaEn,
        int asignacionesVivas,
        int asignacionesSinUso,
        int diasSinUso,
        Optional<String> observacion) {}
