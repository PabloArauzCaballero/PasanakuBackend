package bo.aportaya.publicidad.dominio;

import java.time.LocalTime;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * CU-161 · el horario de una sucursal: tramos {@code (dia, abre, cierra)} en hora de Bolivia, varios por dia (el corte de
 * mediodia). {@code dia} es ISO 8601, 1 = lunes. Un dia sin tramo esta cerrado, como en {@code OpeningHoursSpecification}
 * de schema.org; aca un tramo no cruza la medianoche: se parte en dos.
 */
public record HorarioDeAtencion(List<Tramo> tramos) {

    private static final String FIN_DEL_DIA = "24:00";

    public record Tramo(int dia, String abre, String cierra) {

        int minutoDeApertura() {
            return minuto(abre);
        }

        int minutoDeCierre() {
            return minuto(cierra);
        }
    }

    public HorarioDeAtencion {
        tramos = tramos.stream()
                .sorted(Comparator.comparingInt(Tramo::dia).thenComparingInt(Tramo::minutoDeApertura))
                .toList();
    }

    /** El primer tramo que no cierra despues de abrir o que pisa al anterior de su dia; vacio si el horario es valido. */
    public Optional<Tramo> primerTramoInvalido() {
        Tramo previo = null;
        for (Tramo t : tramos) {
            boolean alReves = t.minutoDeCierre() <= t.minutoDeApertura();
            boolean pisado =
                    previo != null && previo.dia() == t.dia() && t.minutoDeApertura() < previo.minutoDeCierre();
            if (alReves || pisado) {
                return Optional.of(t);
            }
            previo = t;
        }
        return Optional.empty();
    }

    private static int minuto(String hora) {
        return FIN_DEL_DIA.equals(hora) ? 24 * 60 : LocalTime.parse(hora).toSecondOfDay() / 60;
    }
}
