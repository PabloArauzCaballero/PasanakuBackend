package bo.aportaya.publicidad.dominio;

import java.math.BigDecimal;
import java.util.UUID;

/** La nota de credito que corrige una factura de publicidad: por su total, pendiente hasta que otra persona la resuelva. */
public record NotaDeCredito(
        UUID id, UUID facturaId, String motivo, BigDecimal monto, String moneda, String estado, UUID solicitadaPor) {}
