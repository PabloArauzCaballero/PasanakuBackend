package bo.aportaya.cumplimiento.dominio;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

/** CU-55 · alguien en la lista de un incidente, solo por su identificador, y cuando le quedo guardado el aviso. */
public record PersonaAfectada(
        UUID usuarioId, Optional<OffsetDateTime> avisadoEn, Optional<AvisoPorOtroMedio> porOtroMedio) {}
