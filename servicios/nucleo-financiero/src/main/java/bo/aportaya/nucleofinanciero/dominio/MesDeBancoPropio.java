package bo.aportaya.nucleofinanciero.dominio;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Lo que entro y salio del banco de la empresa en un mes (su primer dia), sumado en la base. */
public record MesDeBancoPropio(LocalDate mes, BigDecimal debe, BigDecimal haber) {}
