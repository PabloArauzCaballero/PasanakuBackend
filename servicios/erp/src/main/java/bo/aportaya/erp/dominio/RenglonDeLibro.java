package bo.aportaya.erp.dominio;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/** Lo que la pantalla de la empresa lee o registra. */
public record RenglonDeLibro(
        UUID documentoId,
        String clase,
        LocalDate fecha,
        String numero,
        String contraparte,
        String documentoDeLaContraparte,
        BigDecimal monto,
        BigDecimal iva,
        String moneda,
        boolean anulada) {}
