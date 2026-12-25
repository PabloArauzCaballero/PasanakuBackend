package bo.aportaya.plataforma.mensajeria;

import bo.aportaya.plataforma.dominio.PeriodoDeTablero;
import java.util.Arrays;
import java.util.List;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.jooq.ResultQuery;
import org.jooq.impl.DSL;

/**
 * Cuantas personas DISTINTAS hay detras de un valor (ADR-098): cinco retiros de una persona son una. Solo el dueño puede
 * contarlas: tres del lunes y tres del martes pueden ser las mismas tres, y {@code auditoria} no recibe quienes son.
 *
 * @param total personas distintas de todo el periodo
 * @param partesOcultas los dias de un mes, o los meses de un año, con menos personas que el minimo
 * @param enPartesOcultas personas distintas de todas esas partes juntas: lo que se veria restando las demas al total
 * @param esSaldo una foto al cierre: el valor del mes ES el de su ultimo dia
 * @param deImportes una razon entre importes: quien ya ve cada movimiento en el libro la puede calcular
 */
public record PersonasDetras(
        long total, List<String> partesOcultas, long enPartesOcultas, boolean esSaldo, boolean deImportes) {

    public PersonasDetras {
        partesOcultas = List.copyOf(partesOcultas);
    }

    /**
     * @param hechos dos columnas, en este orden: el dia de La Paz ({@code date}) y quien ({@code uuid})
     */
    public static PersonasDetras contar(
            DSLContext dsl, PeriodoDeTablero periodo, int minimo, ResultQuery<? extends Record> hechos) {
        String parte =
                switch (periodo.codigo().length()) {
                    case 4 -> "YYYY-MM";
                    case 7 -> "YYYY-MM-DD";
                    default -> null; // un dia no tiene partes
                };
        Record r = dsl.fetchOne(
                """
                WITH hechos (dia, quien) AS ({0}),
                     detras AS (SELECT DISTINCT to_char(dia, {1}::text) AS parte, quien FROM hechos WHERE quien IS NOT NULL),
                     ocultas AS (SELECT parte FROM detras WHERE parte IS NOT NULL GROUP BY parte HAVING count(*) < {2})
                SELECT (SELECT count(DISTINCT quien) FROM detras),
                       ARRAY(SELECT parte FROM ocultas ORDER BY parte)::text[],
                       (SELECT count(DISTINCT quien) FROM detras WHERE parte IN (SELECT parte FROM ocultas))
                """,
                hechos, DSL.val(parte), DSL.val(minimo));
        return new PersonasDetras(
                r.get(0, Long.class), List.of(r.get(1, String[].class)), r.get(2, Long.class), false, false);
    }

    /**
     * Un saldo se deduce de dos formas: restando dos cierres se ve a quienes lo MOVIERON, y mirando uno solo, a quienes lo
     * tienen. Tienen que ser bastantes los dos.
     */
    public static PersonasDetras deSaldo(PersonasDetras loMovieron, long loTienen) {
        return new PersonasDetras(
                Math.min(loMovieron.total, loTienen),
                loMovieron.partesOcultas,
                loMovieron.enPartesOcultas,
                true,
                false);
    }

    /**
     * Una razon entre saldos: quien conoce uno despeja el otro. Por eso el minimo se cumple en CADA uno y no en la union: 25
     * personas cubiertas no protegen a la unica que devolvio.
     */
    public static PersonasDetras deRazon(PersonasDetras... saldos) {
        long total =
                Arrays.stream(saldos).mapToLong(PersonasDetras::total).min().orElse(0);
        return new PersonasDetras(total, List.of(), 0, true, true);
    }
}
