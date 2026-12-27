package bo.aportaya.publicidad.dominio;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

/** Una factura de publicidad como la ve quien corrige: si ya tiene cobros y su nota pendiente o aprobada. */
public record FacturaCorregible(
        UUID id,
        String razonSocial,
        String periodo,
        BigDecimal monto,
        String moneda,
        OffsetDateTime generadaEn,
        boolean conCobros,
        NotaDeCredito nota) {}
