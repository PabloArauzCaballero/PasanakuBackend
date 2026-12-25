package bo.aportaya.garantia.dominio;

import bo.aportaya.plataforma.dominio.CalendarioHabil;
import java.time.OffsetDateTime;
import java.time.ZoneId;

/**
 * Los dias habiles que le quedaban a la persona cuando se pauso su plazo (R-GAR-22). El dia de la pausa cuenta entero: el
 * ultimo dia todavia es un dia, y nunca son menos de uno ni mas que el plazo completo.
 */
public final class DiasQueQuedaban {

    private static final ZoneId LA_PAZ = ZoneId.of("America/La_Paz");

    private DiasQueQuedaban() {}

    public static int de(OffsetDateTime pausa, OffsetDateTime limite, int plazoCompleto, CalendarioHabil calendario) {
        var desde = pausa.atZoneSameInstant(LA_PAZ).toLocalDate();
        var hasta = limite.atZoneSameInstant(LA_PAZ).toLocalDate();
        long habiles =
                desde.datesUntil(hasta.plusDays(1)).filter(calendario::esHabil).count();
        return Math.clamp(habiles, 1, plazoCompleto);
    }
}
