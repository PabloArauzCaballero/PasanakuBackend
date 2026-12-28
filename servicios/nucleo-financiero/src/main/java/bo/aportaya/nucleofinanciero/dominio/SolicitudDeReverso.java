package bo.aportaya.nucleofinanciero.dominio;

import bo.aportaya.plataforma.dominio.Dinero;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

/** CU-14 · un reverso pedido, en el estado en que este. {@code solicitadaPor} falta en los de antes de que existiera la solicitud. */
public record SolicitudDeReverso(
        UUID id,
        UUID transaccionOriginalId,
        String tipoDeTransaccion,
        Optional<UUID> obligacionId,
        String tipo,
        String motivo,
        Dinero importe,
        String estado,
        Optional<UUID> solicitadaPor,
        OffsetDateTime solicitadaEn,
        Optional<UUID> resueltaPor,
        Optional<OffsetDateTime> resueltaEn,
        Optional<String> motivoRechazo,
        Optional<UUID> transaccionReversoId,
        boolean restitucionPendiente) {

    public boolean pendiente() {
        return "SOLICITADA".equals(estado);
    }
}
