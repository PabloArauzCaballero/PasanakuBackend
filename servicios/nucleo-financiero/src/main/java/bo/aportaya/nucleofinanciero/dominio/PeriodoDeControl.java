package bo.aportaya.nucleofinanciero.dominio;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.Optional;

/** CU-192 · los dias que revisa el control, en dias de Bolivia y con los dos extremos incluidos. */
public record PeriodoDeControl(LocalDate desde, LocalDate hasta) {

    public static final ZoneId BOLIVIA = ZoneId.of("America/La_Paz");
    private static final int DIAS_POR_OMISION = 30;
    private static final int DIAS_MAXIMOS = 366;

    public PeriodoDeControl {
        if (hasta.isBefore(desde) || ChronoUnit.DAYS.between(desde, hasta) >= DIAS_MAXIMOS) {
            throw new ErrorDeNegocio(
                    CodigoError.de(192, 1),
                    "El periodo va de una fecha a otra igual o posterior, y abarca hasta " + DIAS_MAXIMOS + " dias.");
        }
    }

    public static PeriodoDeControl de(Optional<LocalDate> desde, Optional<LocalDate> hasta, LocalDate hoy) {
        LocalDate fin = hasta.orElse(hoy);
        return new PeriodoDeControl(desde.orElse(fin.minusDays(DIAS_POR_OMISION)), fin);
    }

    public OffsetDateTime inicio() {
        return desde.atStartOfDay(BOLIVIA).toOffsetDateTime();
    }

    /** El primer instante que ya no entra. */
    public OffsetDateTime fin() {
        return hasta.plusDays(1).atStartOfDay(BOLIVIA).toOffsetDateTime();
    }
}
