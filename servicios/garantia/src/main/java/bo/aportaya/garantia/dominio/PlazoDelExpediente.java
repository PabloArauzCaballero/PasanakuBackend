package bo.aportaya.garantia.dominio;

import bo.aportaya.plataforma.dominio.CalendarioHabil;
import bo.aportaya.plataforma.dominio.PlazoHabil;
import java.time.OffsetDateTime;

/**
 * Hasta cuando puede responder la persona: el final (23:59:59 de La Paz) del ultimo dia habil, sin contar el dia desde el
 * que corre. Es el criterio de las medidas de cuenta (CU-134, {@code PlazosDeMedida}). Puro: recibe el calendario.
 *
 * <p>Se calcula UNA vez y se guarda (R-GAR-01): si cambia la tabla de feriados, a nadie se le mueve la fecha.
 */
public final class PlazoDelExpediente {

    private PlazoDelExpediente() {}

    public static OffsetDateTime limite(OffsetDateTime desde, int diasHabiles, CalendarioHabil calendario) {
        if (diasHabiles < 1) {
            throw new IllegalArgumentException("El plazo para defenderse es de al menos un dia habil");
        }
        return PlazoHabil.limite(desde.toInstant(), diasHabiles, calendario);
    }
}
