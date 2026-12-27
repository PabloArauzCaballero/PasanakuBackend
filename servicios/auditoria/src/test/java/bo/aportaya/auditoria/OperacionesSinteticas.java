package bo.aportaya.auditoria;

import bo.aportaya.plataforma.dominio.PeriodoDeTablero;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * Un año de operaciones inventadas, siempre el mismo para la misma semilla: meses con mucha y con poca gente, meses vacios,
 * reversos meses despues, posiciones que se abren y se cierran, y operaciones que aparecen tarde.
 */
final class OperacionesSinteticas {

    /**
     * Lo que movio una operacion un dia. Un reverso es otro hecho de la misma incognita, con signo contrario y su propia fecha.
     *
     * @param sabido desde que dia la ve quien calcula
     * @param importe centavos; en la tasa, 1 si no se pago a tiempo
     */
    record Hecho(int incognita, String serie, int persona, LocalDate dia, LocalDate sabido, int signo, long importe) {}

    static final int ANIO = 2044;

    /** Cuantas personas mueven importes. */
    static final int CON_IMPORTES = 12;

    private static final LocalDate FIN = LocalDate.of(ANIO, 12, 31);

    private final long semilla;
    private int sorteos;
    private final List<Hecho> hechos = new ArrayList<>();
    private int incognitas;

    OperacionesSinteticas(long semilla) {
        this.semilla = semilla;
        for (int mes = 1; mes <= 12; mes++) {
            importes("CARGADO", mes, 14);
            importes("RETIRADO", mes, 4 + azar(7));
            importes("RECUPERADO", mes, azar(9));
            importes("INVERTIDO", mes, 4 + azar(9));
            for (int persona = 0; persona < 40; persona++) {
                if (azar(10) < 7) {
                    LocalDate dia = diaDe(mes);
                    hechos.add(new Hecho(
                            incognitas++, "MORA", persona, dia, dia, 1, azar(mes % 3 == 0 ? 20 : 4) == 0 ? 1 : 0));
                }
            }
        }
    }

    private void importes(String serie, int mes, int cuantas) {
        for (int i = 0; i < cuantas; i++) {
            LocalDate dia = diaDe(mes);
            LocalDate sabido = azar(60) == 0 ? dia.plusDays(45) : dia;
            int persona = azar(CON_IMPORTES);
            // Cada tanto, un importe tan grande que solo el es casi todo el mes.
            long importe = 1 + azar(!serie.equals("CARGADO") && azar(25) == 0 ? 2_000_000_000 : 9_000_000);
            hechos.add(new Hecho(incognitas, serie, persona, dia, sabido, 1, importe));
            LocalDate reverso = sabido.plusDays(1 + azar(80));
            if (azar(esSaldo(serie) ? 2 : 6) == 0 && !reverso.isAfter(FIN)) {
                hechos.add(new Hecho(incognitas, serie, persona, reverso, reverso, -1, importe));
            }
            incognitas++;
        }
    }

    /** Un numero entre 0 y {@code tope} sin incluirlo, siempre el mismo para la misma semilla. */
    private int azar(int tope) {
        byte[] sorteo = (semilla + ":" + sorteos++).getBytes(StandardCharsets.UTF_8);
        return (int) ((UUID.nameUUIDFromBytes(sorteo).getLeastSignificantBits() & 0xFFFFFFFFFFL) % tope);
    }

    private LocalDate diaDe(int mes) {
        return LocalDate.of(ANIO, mes, 1 + azar(28));
    }

    int incognitas() {
        return incognitas;
    }

    List<Hecho> todos() {
        return hechos;
    }

    /** De un saldo, la foto al cierre: suma todo lo anterior. */
    static boolean esSaldo(String serie) {
        return serie.equals("INVERTIDO");
    }

    /** Los hechos del periodo que esa noche ya se sabian. */
    List<Hecho> de(String serie, String periodo, LocalDate noche) {
        var rango = PeriodoDeTablero.de(periodo).rango();
        return hechos.stream()
                .filter(h -> h.serie().equals(serie) && h.sabido().isBefore(noche))
                .filter(h -> (esSaldo(serie) || !h.dia().isBefore(rango.inicio()))
                        && !h.dia().isAfter(rango.fin()))
                .toList();
    }

    /** Que operaciones suma ese valor, y con que signo. */
    int[] suma(List<Hecho> cuales) {
        int[] s = new int[incognitas];
        cuales.forEach(h -> s[h.incognita()] += h.signo());
        return s;
    }

    /** Las incognitas de los importes de esas personas. */
    BitSet importesDe(int... personas) {
        var suyas = new BitSet(incognitas);
        hechos.stream()
                .filter(h -> !h.serie().equals("MORA") && IntStream.of(personas).anyMatch(p -> p == h.persona()))
                .forEach(h -> suyas.set(h.incognita()));
        return suyas;
    }

    static long total(List<Hecho> cuales) {
        return cuales.stream().mapToLong(h -> h.signo() * h.importe()).sum();
    }

    /** Lo que puso cada persona, como lo miden los servicios: operado en ese periodo y sin lo que se deshizo dentro de el. */
    static Map<Integer, Long> porPersona(List<Hecho> cuales, LocalDate desde) {
        var deshechas =
                cuales.stream().filter(h -> h.signo() < 0).map(Hecho::incognita).collect(Collectors.toSet());
        return cuales.stream()
                .filter(h -> h.signo() > 0 && !h.dia().isBefore(desde) && !deshechas.contains(h.incognita()))
                .collect(Collectors.groupingBy(Hecho::persona, Collectors.summingLong(Hecho::importe)));
    }

    static long personas(List<Hecho> cuales, String periodo) {
        return porPersona(cuales, inicio(periodo)).size();
    }

    /** El de los que operaron en el periodo y, en un saldo, tambien el de todos los que estan. */
    static BigDecimal margen(String serie, List<Hecho> cuales, String periodo) {
        BigDecimal propio = margen(porPersona(cuales, inicio(periodo)));
        return esSaldo(serie) ? propio.min(margen(porPersona(cuales, LocalDate.EPOCH))) : propio;
    }

    /** Lo de todos menos los dos mayores, en porcentaje del mayor. */
    static BigDecimal margen(Map<Integer, Long> partes) {
        var mayores = partes.values().stream().sorted(Comparator.reverseOrder()).toList();
        if (mayores.size() < 3) {
            return BigDecimal.ZERO;
        }
        long resto = mayores.stream().skip(2).mapToLong(Long::longValue).sum();
        return BigDecimal.valueOf(resto)
                .multiply(BigDecimal.valueOf(100))
                .divide(BigDecimal.valueOf(mayores.getFirst()), 2, RoundingMode.DOWN);
    }

    private static LocalDate inicio(String periodo) {
        return PeriodoDeTablero.de(periodo).rango().inicio();
    }

    /** Los dias del primer trimestre con hechos de cualquier serie, los doce meses y el año. */
    List<String> periodos() {
        var p = new ArrayList<>(hechos.stream()
                .filter(h -> h.dia().getMonthValue() <= 3)
                .map(h -> h.dia().toString())
                .distinct()
                .sorted()
                .toList());
        IntStream.rangeClosed(1, 12).forEach(m -> p.add("%d-%02d".formatted(ANIO, m)));
        p.add(String.valueOf(ANIO));
        return p;
    }
}
