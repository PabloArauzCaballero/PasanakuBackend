package bo.aportaya.garantia.infraestructura;

import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Periodo;
import bo.aportaya.plataforma.dominio.PeriodoDeTablero;
import bo.aportaya.plataforma.mensajeria.PersonasDetras;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Repository;

/**
 * Tableros · los numeros de RIESGO y FINANZAS cuyo dueño es {@code garantia}. El saldo del fondo sale de la cadena de
 * {@code movimiento_fondo} (el ultimo {@code saldo_resultante} de cada fondo a la fecha), no de la cabecera de
 * {@code fondo_garantia}, que es cache. Fechas en hora de La Paz.
 *
 * <p>R7-21: cada suma va POR MONEDA, nunca mezclada (regla 91.1.2). {@code cobertura_incumplimiento},
 * {@code abono_recuperacion} y {@code movimiento_fondo} no tienen columna {@code moneda}: la de cada fila es la de la
 * fila a la que apunta por FK y de la que sale su importe ({@code fondo_garantia.moneda} para la cobertura y el
 * movimiento, {@code deuda_participante.moneda} para el abono). Sin filas, la lista es vacia: no hay un cero inventado.
 */
@Repository
public class IndicadoresDeGarantiaRepositorio {

    private static final LocalDate ORIGEN = LocalDate.EPOCH;

    /** La suma de una moneda y cuantas filas la sostienen. */
    public record Suma(Moneda moneda, BigDecimal total, long casos) {}

    /** Lo cubierto por el fondo en el rango: coberturas aplicadas que no se rechazaron ni se reversaron. */
    public List<Suma> cubierto(DSLContext dsl, LocalDate desde, LocalDate hasta) {
        return sumas(dsl.fetch(
                """
                SELECT f.moneda, SUM(c.monto_cubierto), count(*)
                  FROM garantia.cobertura_incumplimiento c
                  JOIN garantia.fondo_garantia f ON f.id = c.fondo_id
                 WHERE c.aplicada_en IS NOT NULL AND c.estado NOT IN ('RECHAZADA', 'REVERSADA')
                   AND (c.aplicada_en AT TIME ZONE 'America/La_Paz')::date BETWEEN ? AND ?
                 GROUP BY f.moneda ORDER BY f.moneda
                """,
                desde,
                hasta));
    }

    /** Lo recuperado de deudas cubiertas en el rango: abonos no revertidos, en la moneda de su deuda. */
    public List<Suma> recuperado(DSLContext dsl, LocalDate desde, LocalDate hasta) {
        return sumas(dsl.fetch(
                """
                SELECT d.moneda, SUM(a.monto), count(*)
                  FROM garantia.abono_recuperacion a
                  JOIN garantia.deuda_participante d ON d.id = a.deuda_id
                 WHERE a.revertido_en IS NULL AND (a.fecha AT TIME ZONE 'America/La_Paz')::date BETWEEN ? AND ?
                 GROUP BY d.moneda ORDER BY d.moneda
                """,
                desde,
                hasta));
    }

    /** De quienes eran los incumplimientos que el fondo cubrio (ADR-098). */
    public PersonasDetras personasCubiertas(DSLContext dsl, PeriodoDeTablero periodo, int minimo) {
        return contar(
                dsl,
                periodo,
                minimo,
                """
                        SELECT h.* FROM (SELECT (c.aplicada_en AT TIME ZONE 'America/La_Paz')::date AS dia, r.usuario_id
                          FROM garantia.cobertura_incumplimiento c
                          JOIN garantia.registro_incumplimiento r ON r.id = c.registro_id
                         WHERE c.aplicada_en IS NOT NULL AND c.estado NOT IN ('RECHAZADA', 'REVERSADA')) h WHERE h.dia BETWEEN ? AND ?
                        """);
    }

    /** Quienes devolvieron algo de lo que el fondo cubrio. */
    public PersonasDetras personasQueDevolvieron(DSLContext dsl, PeriodoDeTablero periodo, int minimo) {
        return contar(
                dsl,
                periodo,
                minimo,
                """
                        SELECT h.* FROM (SELECT (a.fecha AT TIME ZONE 'America/La_Paz')::date AS dia, d.usuario_id
                          FROM garantia.abono_recuperacion a
                          JOIN garantia.deuda_participante d ON d.id = a.deuda_id
                         WHERE a.revertido_en IS NULL) h WHERE h.dia BETWEEN ? AND ?
                        """);
    }

    /** Lo cubierto y lo recuperado, acumulados: quien conoce uno despeja el otro, asi que el minimo va en cada uno. */
    public PersonasDetras personasDeLaRecuperacion(DSLContext dsl, PeriodoDeTablero periodo, int minimo) {
        var hastaElCierre = new PeriodoDeTablero(
                periodo.codigo(), Periodo.de(ORIGEN, periodo.rango().fin()));
        return PersonasDetras.deRazon(
                PersonasDetras.deSaldo(
                        personasCubiertas(dsl, periodo, minimo),
                        personasCubiertas(dsl, hastaElCierre, minimo).total()),
                PersonasDetras.deSaldo(
                        personasQueDevolvieron(dsl, periodo, minimo),
                        personasQueDevolvieron(dsl, hastaElCierre, minimo).total()));
    }

    /** Los mismos dos y el saldo de los fondos. */
    public PersonasDetras personasDeLaCobertura(DSLContext dsl, PeriodoDeTablero periodo, int minimo) {
        long pusieron = Math.min(
                personasQuePusieronEnElFondo(
                        dsl, periodo.rango().inicio(), periodo.rango().fin()),
                personasQuePusieronEnElFondo(dsl, ORIGEN, periodo.rango().fin()));
        return PersonasDetras.deRazon(
                personasDeLaRecuperacion(dsl, periodo, minimo),
                new PersonasDetras(pusieron, List.of(), 0, true, false));
    }

    /**
     * El fondo guarda participantes, y una persona es uno por grupo. Dentro de UN fondo si son personas distintas: el que mas
     * tiene es un piso seguro. Lo que no dice de quien es no se cuenta.
     */
    private static long personasQuePusieronEnElFondo(DSLContext dsl, LocalDate desde, LocalDate hasta) {
        return dsl.fetchSingle(
                        """
                        SELECT COALESCE(max(n), 0) FROM (
                            SELECT count(DISTINCT m.referencia_id) AS n FROM garantia.movimiento_fondo m
                             WHERE m.referencia_tipo = 'PARTICIPANTE'
                               AND (m.fecha AT TIME ZONE 'America/La_Paz')::date BETWEEN ? AND ?
                             GROUP BY m.fondo_id) f
                        """,
                        desde,
                        hasta)
                .get(0, Long.class);
    }

    private static PersonasDetras contar(DSLContext dsl, PeriodoDeTablero periodo, int minimo, String hechos) {
        return PersonasDetras.contar(
                dsl,
                periodo,
                minimo,
                DSL.resultQuery(
                        hechos, periodo.rango().inicio(), periodo.rango().fin()));
    }

    /** El saldo de todos los fondos al cierre del dia: el ultimo resultante de cada uno, por la moneda del fondo. */
    public List<Suma> saldoDeLosFondos(DSLContext dsl, LocalDate al) {
        return sumas(dsl.fetch(
                """
                SELECT u.moneda, SUM(u.saldo_resultante), count(*) FROM (
                    SELECT DISTINCT ON (m.fondo_id) f.moneda, m.saldo_resultante
                      FROM garantia.movimiento_fondo m
                      JOIN garantia.fondo_garantia f ON f.id = m.fondo_id
                     WHERE (m.fecha AT TIME ZONE 'America/La_Paz')::date <= ?
                     ORDER BY m.fondo_id, m.fecha DESC, m.id DESC) u
                 GROUP BY u.moneda ORDER BY u.moneda
                """,
                al));
    }

    private static List<Suma> sumas(List<? extends Record> filas) {
        return filas.stream()
                .map(r -> new Suma(
                        Moneda.valueOf(r.get(0, String.class)), r.get(1, BigDecimal.class), r.get(2, Long.class)))
                .toList();
    }
}
