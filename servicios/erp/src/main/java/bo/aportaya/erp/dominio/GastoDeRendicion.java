package bo.aportaya.erp.dominio;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Lo que la pantalla de la empresa lee o registra. */
public record GastoDeRendicion(
        LocalDate fecha, String emisor, String descripcion, String numeroComprobante, BigDecimal monto) {}
