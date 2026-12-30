package bo.aportaya.aportes.dominio;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

/** CU-19 · un reembolso aprobado cuya plata el libro todavia no confirmo. */
public record PorDevolver(
        UUID reembolsoId,
        UUID pagoId,
        String canal,
        BigDecimal monto,
        String moneda,
        String motivo,
        OffsetDateTime aprobadoEn) {}
