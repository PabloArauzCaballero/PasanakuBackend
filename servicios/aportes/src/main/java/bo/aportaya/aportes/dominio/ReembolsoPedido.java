package bo.aportaya.aportes.dominio;

import bo.aportaya.plataforma.dominio.Dinero;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

/** CU-19 · un reembolso en el estado en que este. {@code resueltoPor} falta si sigue pendiente o si lo resolvio el sistema. */
public record ReembolsoPedido(
        UUID reembolsoId,
        UUID pagoId,
        UUID obligacionId,
        String motivo,
        Dinero monto,
        String estado,
        UUID solicitadoPor,
        OffsetDateTime solicitadoEn,
        Optional<UUID> resueltoPor,
        Optional<OffsetDateTime> resueltoEn,
        Optional<String> motivoRechazo,
        String canal) {}
