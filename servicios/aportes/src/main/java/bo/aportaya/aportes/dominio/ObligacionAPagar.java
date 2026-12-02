package bo.aportaya.aportes.dominio;

import bo.aportaya.plataforma.dominio.Dinero;
import java.time.LocalDate;
import java.util.UUID;

/**
 * B-39 · lo que se le muestra a quien paga una obligacion: el saldo pendiente exacto con su moneda, el estado y el
 * vencimiento. {@code participanteId} sirve para preguntar la pertenencia; la API no lo devuelve.
 */
public record ObligacionAPagar(
        UUID id,
        UUID grupoId,
        UUID periodoId,
        UUID participanteId,
        String tipo,
        Dinero pendiente,
        String estado,
        LocalDate vence) {}
