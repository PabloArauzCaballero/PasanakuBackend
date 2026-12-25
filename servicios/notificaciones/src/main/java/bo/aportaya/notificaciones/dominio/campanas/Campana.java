package bo.aportaya.notificaciones.dominio.campanas;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

public record Campana(
        UUID id,
        String nombre,
        TextoDeCampana texto,
        String publico,
        String objetivo,
        String estado,
        Optional<OffsetDateTime> programadaPara,
        UUID creadaPor,
        OffsetDateTime creadaEn,
        int edicion,
        Optional<UUID> revisadaPor,
        Optional<OffsetDateTime> revisadaEn,
        Optional<String> motivoRechazo,
        Optional<OffsetDateTime> preparadaEn,
        Optional<OffsetDateTime> finalizadaEn) {}
