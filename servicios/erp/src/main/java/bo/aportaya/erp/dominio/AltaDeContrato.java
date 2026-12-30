package bo.aportaya.erp.dominio;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/** Lo que la pantalla de la empresa lee o registra. */
public record AltaDeContrato(
        UUID terceroId,
        String numero,
        String objeto,
        LocalDate inicio,
        LocalDate fin,
        BigDecimal monto,
        String moneda,
        UUID reemplazaA) {}
