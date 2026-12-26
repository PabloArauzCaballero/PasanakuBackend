package bo.aportaya.identidad.aplicacion;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

/** A quien se pidio darle un rol, hasta cuando y por que, mientras espera a la segunda persona (ADR-095). */
public record AsignacionPedida(
        UUID usuarioId, String ambito, Optional<OffsetDateTime> vigenteHasta, String justificacion) {}
