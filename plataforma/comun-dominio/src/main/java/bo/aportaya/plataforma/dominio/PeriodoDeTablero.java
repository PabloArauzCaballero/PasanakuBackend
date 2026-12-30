package bo.aportaya.plataforma.dominio;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Un periodo de tablero (CU-98): {@code AAAA}, {@code AAAA-MM} o {@code AAAA-MM-DD}, con el rango de dias que cubre.
 *
 * <p>En {@code indicador_kpi} solo entran periodos CERRADOS (tableros, ambiguedad A7): el dia de hoy, el mes en curso y
 * el año en curso no tienen valor definitivo hasta terminar. Del mes en curso solo salen cantidades no sensibles,
 * provisorias y aparte ({@link #mesEnCurso}).
 */
public record PeriodoDeTablero(String codigo, Periodo rango) {

    public PeriodoDeTablero {
        Objects.requireNonNull(codigo, "codigo");
        Objects.requireNonNull(rango, "rango");
    }

    public static PeriodoDeTablero de(String codigo) {
        try {
            return switch (codigo == null ? -1 : codigo.length()) {
                case 4 -> anio(Integer.parseInt(codigo));
                case 7 -> mes(YearMonth.parse(codigo));
                case 10 -> dia(LocalDate.parse(codigo));
                default ->
                    throw new ErrorDeDominio("El periodo es AAAA, AAAA-MM o AAAA-MM-DD; llego «" + codigo + "».");
            };
        } catch (NumberFormatException | DateTimeParseException mal) {
            throw new ErrorDeDominio("El periodo es AAAA, AAAA-MM o AAAA-MM-DD; llego «" + codigo + "».");
        }
    }

    public static PeriodoDeTablero dia(LocalDate dia) {
        return new PeriodoDeTablero(dia.toString(), Periodo.de(dia, dia));
    }

    public static PeriodoDeTablero mes(YearMonth mes) {
        return new PeriodoDeTablero(mes.toString(), Periodo.de(mes.atDay(1), mes.atEndOfMonth()));
    }

    public static PeriodoDeTablero anio(int anio) {
        return new PeriodoDeTablero(
                String.valueOf(anio), Periodo.de(LocalDate.of(anio, 1, 1), LocalDate.of(anio, 12, 31)));
    }

    /** El mes de {@code hoy}, con el rango cortado en hoy: lo que vence despues todavia no paso. */
    public static PeriodoDeTablero mesEnCurso(LocalDate hoy) {
        YearMonth mes = YearMonth.from(hoy);
        return new PeriodoDeTablero(mes.toString(), Periodo.de(mes.atDay(1), hoy));
    }

    /** El periodo inmediatamente anterior, de la misma granularidad: el dia, el mes o el año previo. */
    public PeriodoDeTablero anterior() {
        LocalDate diaPrevio = rango.inicio().minusDays(1);
        return switch (codigo.length()) {
            case 4 -> anio(diaPrevio.getYear());
            case 7 -> mes(YearMonth.from(diaPrevio));
            default -> dia(diaPrevio);
        };
    }

    /** Los periodos que CIERRAN con el dia de ayer: siempre ayer; el mes, si ayer fue fin de mes; el año, si fin de año. */
    public static List<PeriodoDeTablero> cerradosAl(LocalDate hoy) {
        LocalDate ayer = hoy.minusDays(1);
        var cerrados = new ArrayList<PeriodoDeTablero>();
        cerrados.add(dia(ayer));
        if (hoy.getDayOfMonth() == 1) {
            cerrados.add(mes(YearMonth.from(ayer)));
        }
        if (hoy.getDayOfYear() == 1) {
            cerrados.add(anio(ayer.getYear()));
        }
        return List.copyOf(cerrados);
    }

    /** Lo que cerro en los ultimos {@code dias} dias, del mas viejo al mas nuevo: cada dia, y el mes y el año si cerraron. */
    public static List<PeriodoDeTablero> cerradosEnLosUltimos(int dias, LocalDate hoy) {
        if (dias < 1) {
            throw new ErrorDeDominio("La ventana es de al menos un dia.");
        }
        var cerrados = new ArrayList<PeriodoDeTablero>();
        for (int atras = dias - 1; atras >= 0; atras--) {
            cerrados.addAll(cerradosAl(hoy.minusDays(atras)));
        }
        return List.copyOf(cerrados);
    }

    /**
     * El relleno: los ultimos {@code dias} dias cerrados, los ultimos {@code meses} meses cerrados y los años cerrados
     * que esos meses tocan. Recalcular un periodo ya guardado no lo pisa, asi que el relleno es idempotente.
     */
    public static List<PeriodoDeTablero> relleno(LocalDate hoy, int meses, int dias) {
        if (meses < 0 || dias < 0) {
            throw new ErrorDeDominio("El relleno no va hacia el futuro.");
        }
        var periodos = new ArrayList<PeriodoDeTablero>();
        for (int d = dias; d >= 1; d--) {
            periodos.add(dia(hoy.minusDays(d)));
        }
        YearMonth actual = YearMonth.from(hoy);
        for (int m = meses; m >= 1; m--) {
            periodos.add(mes(actual.minusMonths(m)));
        }
        if (meses > 0) {
            for (int a = actual.minusMonths(meses).getYear(); a < hoy.getYear(); a++) {
                periodos.add(anio(a));
            }
        }
        return List.copyOf(periodos);
    }
}
