package bo.aportaya.inversiones.infraestructura;

import bo.aportaya.plataforma.dominio.PeriodoDeTablero;
import bo.aportaya.plataforma.mensajeria.PersonasDetras;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Repository;

/**
 * Tableros · el saldo invertido al cierre de un dia: el principal de las posiciones ya constituidas y todavia no
 * cerradas a esa fecha. Se reconstruye a cualquier fecha. Hoy el aliado es un SIMULADO (ver README): el numero es
 * sintetico hasta que exista un aliado real.
 */
@Repository
public class IndicadoresDeInversionRepositorio {

    /** El saldo de UNA moneda: {@code moneda} es la de las filas sumadas (regla 91.1.2). */
    public record Suma(String moneda, BigDecimal total, long casos) {}

    /**
     * Un renglon por moneda, nunca un total que mezcle: quien publica decide que hacer si hay mas de una. Vacio si no
     * hay posiciones vivas a esa fecha.
     */
    public List<Suma> invertido(DSLContext dsl, LocalDate al) {
        return dsl.fetch(
                        """
                        SELECT moneda, SUM(principal), count(*) FROM inversiones.posicion_inversion
                         WHERE fecha_constitucion <= ?
                           AND (cerrada_en IS NULL OR (cerrada_en AT TIME ZONE 'America/La_Paz')::date > ?)
                         GROUP BY moneda
                         ORDER BY moneda
                        """,
                        al,
                        al)
                .map(r -> new Suma(r.get(0, String.class), r.get(1, BigDecimal.class), r.get(2, Long.class)));
    }

    /** Quienes abrieron o cerraron una posicion en el periodo, y como tope quienes tienen una viva al cierre (ADR-098). */
    public PersonasDetras personas(DSLContext dsl, PeriodoDeTablero periodo, int minimo) {
        LocalDate desde = periodo.rango().inicio();
        LocalDate hasta = periodo.rango().fin();
        PersonasDetras loMovieron = PersonasDetras.contar(
                dsl,
                periodo,
                minimo,
                DSL.resultQuery(
                        """
                        SELECT fecha_constitucion, usuario_id FROM inversiones.posicion_inversion
                         WHERE fecha_constitucion BETWEEN ? AND ?
                        UNION ALL
                        SELECT (cerrada_en AT TIME ZONE 'America/La_Paz')::date, usuario_id
                          FROM inversiones.posicion_inversion
                         WHERE (cerrada_en AT TIME ZONE 'America/La_Paz')::date BETWEEN ? AND ?
                        """,
                        desde,
                        hasta,
                        desde,
                        hasta));
        long laTienen = dsl.fetchSingle(
                        """
                        SELECT count(DISTINCT usuario_id) FROM inversiones.posicion_inversion
                         WHERE fecha_constitucion <= ?
                           AND (cerrada_en IS NULL OR (cerrada_en AT TIME ZONE 'America/La_Paz')::date > ?)
                        """,
                        hasta,
                        hasta)
                .get(0, Long.class);
        return PersonasDetras.deSaldo(loMovieron, laTienen);
    }
}
