package bo.aportaya.nucleofinanciero.dominio;

import bo.aportaya.plataforma.dominio.Dinero;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

/** Lo que espera la segunda firma.  */
public record PendienteDeReverso(
        UUID solicitudId,
        UUID transaccionOriginalId,
        String tipoDeTransaccion,
        OffsetDateTime ocurridaEn,
        String tipo,
        String motivo,
        UUID solicitadaPor,
        OffsetDateTime solicitadaEn,
        Dinero monto,
        Optional<UUID> asientoId,
        boolean tieneParte) {

    /** Una linea del asiento que se escribiria. */
    public record Linea(String cuentaCodigo, String cuentaNombre, Dinero debe, Dinero haber) {}
}
