package bo.aportaya.publicidad.dominio;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

/** Una factura de publicidad como la ve quien corrige: si tiene cobros, su nota y si erp ya la confirmo. */
public record FacturaCorregible(
        UUID id,
        String razonSocial,
        String periodo,
        BigDecimal monto,
        String moneda,
        OffsetDateTime generadaEn,
        boolean conCobros,
        boolean acreditada,
        NotaDeCredito nota) {}
