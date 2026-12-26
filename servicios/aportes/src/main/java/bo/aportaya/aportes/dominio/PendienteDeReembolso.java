package bo.aportaya.aportes.dominio;

import bo.aportaya.plataforma.dominio.Dinero;
import java.time.OffsetDateTime;
import java.util.UUID;

/** Lo que espera la segunda firma. {@code quienPago} nulo: lo pago el sistema, y de quien es la cuota se comprueba al aprobar. */
public record PendienteDeReembolso(
        UUID reembolsoId,
        UUID pagoId,
        String motivo,
        Dinero monto,
        Dinero montoDelPago,
        UUID solicitadoPor,
        OffsetDateTime solicitadoEn,
        UUID quienPago,
        String canal) {}
