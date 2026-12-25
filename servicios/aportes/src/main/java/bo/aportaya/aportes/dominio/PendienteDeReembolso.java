package bo.aportaya.aportes.dominio;

import bo.aportaya.plataforma.dominio.Dinero;
import java.time.OffsetDateTime;
import java.util.UUID;

/** Lo que espera la segunda firma.  */
public record PendienteDeReembolso(
        UUID reembolsoId,
        UUID pagoId,
        String motivo,
        Dinero monto,
        Dinero montoDelPago,
        UUID solicitadoPor,
        OffsetDateTime solicitadoEn) {}
