package bo.aportaya.conversaciones.dominio.soporte;

import bo.aportaya.plataforma.dominio.CalendarioHabil;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.Set;

/**
 * Suma y mide tiempo DE ATENCION: el plazo de un ticket no corre de noche, en los dias sin atencion ni en feriado
 * nacional (ADR-075 §6). El plazo se calcula una vez y se guarda: cambiar el horario no mueve los ya prometidos.
 */
public record HorarioDeAtencion(
        Set<DayOfWeek> dias, LocalTime desde, LocalTime hasta, ZoneId zona, CalendarioHabil calendario) {

    public HorarioDeAtencion {
        dias = Set.copyOf(dias);
        if (dias.isEmpty() || !desde.isBefore(hasta)) {
            throw new IllegalArgumentException("El horario de atencion necesita al menos un dia y desde < hasta");
        }
    }

    public boolean abiertoEn(OffsetDateTime momento) {
        ZonedDateTime local = momento.atZoneSameInstant(zona);
        return seAtiende(local.toLocalDate())
                && !local.toLocalTime().isBefore(desde)
                && local.toLocalTime().isBefore(hasta);
    }

    /** El momento en que se cumplen {@code plazo} horas de atencion contadas desde {@code inicio}. */
    public OffsetDateTime sumar(OffsetDateTime inicio, Duration plazo) {
        Duration falta = plazo;
        ZonedDateTime cursor = inicio.atZoneSameInstant(zona);
        LocalDate limite = cursor.toLocalDate().plusYears(1);
        for (LocalDate dia = cursor.toLocalDate(); dia.isBefore(limite); dia = dia.plusDays(1)) {
            if (!seAtiende(dia)) {
                continue;
            }
            ZonedDateTime abre = maximo(dia.atTime(desde).atZone(zona), cursor);
            ZonedDateTime cierra = dia.atTime(hasta).atZone(zona);
            if (!abre.isBefore(cierra)) {
                continue;
            }
            Duration tramo = Duration.between(abre, cierra);
            if (falta.compareTo(tramo) <= 0) {
                return abre.plus(falta).toOffsetDateTime().withOffsetSameInstant(ZoneOffset.UTC);
            }
            falta = falta.minus(tramo);
        }
        throw new IllegalStateException("El calendario no deja horas de atencion: revisar feriados y horario");
    }

    /** El momento que quedo {@code plazo} horas de atencion antes de {@code fin}: la vuelta de {@link #sumar}. */
    public OffsetDateTime restar(OffsetDateTime fin, Duration plazo) {
        Duration falta = plazo;
        ZonedDateTime cursor = fin.atZoneSameInstant(zona);
        LocalDate limite = cursor.toLocalDate().minusYears(1);
        for (LocalDate dia = cursor.toLocalDate(); dia.isAfter(limite); dia = dia.minusDays(1)) {
            if (!seAtiende(dia)) {
                continue;
            }
            ZonedDateTime abre = dia.atTime(desde).atZone(zona);
            ZonedDateTime cierra = dia.atTime(hasta).atZone(zona);
            if (cierra.isAfter(cursor)) {
                cierra = cursor;
            }
            if (!abre.isBefore(cierra)) {
                continue;
            }
            Duration tramo = Duration.between(abre, cierra);
            // Justo en la apertura equivale al cierre anterior, que es lo que habria dado sumar.
            if (falta.compareTo(tramo) < 0) {
                return cierra.minus(falta).toOffsetDateTime().withOffsetSameInstant(ZoneOffset.UTC);
            }
            falta = falta.minus(tramo);
        }
        throw new IllegalStateException("El calendario no deja horas de atencion: revisar feriados y horario");
    }

    /** Horas de atencion entre dos momentos; cero si {@code fin} no es posterior. */
    public Duration entre(OffsetDateTime inicio, OffsetDateTime fin) {
        ZonedDateTime a = inicio.atZoneSameInstant(zona);
        ZonedDateTime b = fin.atZoneSameInstant(zona);
        Duration total = Duration.ZERO;
        for (LocalDate dia = a.toLocalDate(); !dia.isAfter(b.toLocalDate()); dia = dia.plusDays(1)) {
            if (!seAtiende(dia)) {
                continue;
            }
            ZonedDateTime abre = maximo(dia.atTime(desde).atZone(zona), a);
            ZonedDateTime cierra = dia.atTime(hasta).atZone(zona);
            if (cierra.isAfter(b)) {
                cierra = b;
            }
            if (abre.isBefore(cierra)) {
                total = total.plus(Duration.between(abre, cierra));
            }
        }
        return total;
    }

    /** El catalogo da por no habil todo fin de semana; si se atiende sabado o domingo, manda el horario. */
    private boolean seAtiende(LocalDate dia) {
        DayOfWeek d = dia.getDayOfWeek();
        boolean finDeSemana = d == DayOfWeek.SATURDAY || d == DayOfWeek.SUNDAY;
        return dias.contains(d) && (finDeSemana || calendario.esHabil(dia));
    }

    private static ZonedDateTime maximo(ZonedDateTime a, ZonedDateTime b) {
        return a.isAfter(b) ? a : b;
    }
}
