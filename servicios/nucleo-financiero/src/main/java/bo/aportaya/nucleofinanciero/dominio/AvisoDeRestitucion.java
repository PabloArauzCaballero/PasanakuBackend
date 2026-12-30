package bo.aportaya.nucleofinanciero.dominio;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

/** CU-245 · a quien se le aviso que debe por un reverso, y su reclamo. */
public record AvisoDeRestitucion(
        UUID id,
        UUID reversoId,
        UUID usuarioId,
        Optional<OffsetDateTime> fechaLimite,
        Optional<String> estadoDelReclamo,
        Optional<String> reclamo,
        Optional<OffsetDateTime> reclamadoEn) {}
