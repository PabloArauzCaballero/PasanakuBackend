package bo.aportaya.tarifas.dominio;

import bo.aportaya.plataforma.dominio.Dinero;
import java.time.OffsetDateTime;
import java.util.UUID;

/** Lo que espera la segunda firma. {@code solicitadaPor} nulo: es anterior a los cuatro ojos y no se autoriza (AP-CU33-04). */
public record PendienteDeDevolucion(
        UUID devolucionId,
        UUID devengoId,
        String motivo,
        String detalle,
        String forma,
        Dinero monto,
        UUID solicitadaPor,
        OffsetDateTime solicitadaEn,
        UUID quienPago,
        UUID reclamoId) {}
