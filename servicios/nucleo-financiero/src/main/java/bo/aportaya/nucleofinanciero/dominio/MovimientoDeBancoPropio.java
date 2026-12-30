package bo.aportaya.nucleofinanciero.dominio;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/** Un movimiento del banco de la empresa segun el mayor. */
public record MovimientoDeBancoPropio(UUID asientoId, LocalDate fecha, BigDecimal debe, BigDecimal haber) {}
