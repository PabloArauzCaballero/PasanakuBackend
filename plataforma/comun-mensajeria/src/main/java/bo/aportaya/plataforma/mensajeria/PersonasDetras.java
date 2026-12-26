package bo.aportaya.plataforma.mensajeria;

import java.math.BigDecimal;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.jooq.ResultQuery;

/**
 * Cuantas personas DISTINTAS hay detras de un valor (ADR-098): cinco retiros de una persona son una. Solo el dueño puede
 * contarlas: {@code auditoria} no recibe quienes son.
 *
 * <p>Se cuenta a quienes operaron en ESE periodo y no se les deshizo dentro de el. A quien solo se le reverso algo de otro mes no:
 * sumando los dos meses su operacion se cancela, y quedarian a la vista los pocos que no se cancelan. Contando asi, en
 * cualquier cuenta con varios meses, el ultimo aporta cinco personas que ningun otro mes puede cancelar.
 *
 * @param esSaldo una foto al cierre: el valor del año es el de su ultimo mes, no la suma. Las areas no lo ven (lo decide {@code auditoria})
 * @param margen solo de un importe: lo que aportan todos menos los dos mas grandes, en porcentaje del mas grande. Con poco margen,
 *     quien puso la segunda parte resta la suya y sabe casi exacto cuanto puso la primera (regla del p %, ADR-098)
 */
public record PersonasDetras(long total, boolean esSaldo, BigDecimal margen) {

    public PersonasDetras(long total, boolean esSaldo) {
        this(total, esSaldo, null);
    }

    /** @param quienes una columna {@code uuid}; las filas sin dueño conocido no se cuentan */
    public static PersonasDetras contar(DSLContext dsl, ResultQuery<? extends Record> quienes) {
        return new PersonasDetras(
                dsl.fetchSingle("SELECT count(DISTINCT quien) FROM ({0}) AS h (quien)", quienes)
                        .get(0, Long.class),
                false);
    }

    /**
     * De un importe: quienes y cuanto pusieron.
     *
     * @param aportes dos columnas, {@code uuid} y {@code numeric}. Lo que no se sabe de quien es va con {@code null}: no suma
     *     personas, y para el margen cuenta como si fuera todo de una sola
     */
    public static PersonasDetras deImportes(DSLContext dsl, ResultQuery<? extends Record> aportes) {
        Record r = dsl.fetchSingle(
                """
                WITH h (quien, monto) AS ({0}),
                     p AS (SELECT quien, SUM(monto) AS m FROM h GROUP BY quien HAVING SUM(monto) > 0)
                SELECT count(quien),
                       CASE WHEN MAX(m) > 0 THEN LEAST(trunc((SUM(m) - MAX(m) - COALESCE((array_agg(m ORDER BY m DESC))[2], 0)) / MAX(m) * 100, 2), 999999) END
                  FROM p
                """,
                aportes);
        return new PersonasDetras(r.get(0, Long.class), false, r.get(1, BigDecimal.class));
    }

    /**
     * De un saldo: restando dos cierres se ve a quienes entraron, y mirando uno solo, a quienes estan. Cuentan las personas que
     * entraron, y vale el margen mas chico de los dos grupos. No alcanza para mostrarlo a las areas: quien SALIO tambien queda en la
     * resta, y no se cuenta. Por eso todo saldo es solo para el libro.
     */
    public static PersonasDetras deUnSaldo(PersonasDetras entraron, PersonasDetras estan) {
        BigDecimal margen = entraron.margen == null || estan.margen == null ? null : entraron.margen.min(estan.margen);
        return new PersonasDetras(entraron.total, true, margen);
    }

    /**
     * Una tasa por su denominador da el numerador, y la resta da a los demas: 1 de 25 en mora habla de una persona, y 24 de 25
     * tambien. Tienen que ser bastantes los dos grupos.
     */
    public static PersonasDetras deTasa(PersonasDetras numerador, PersonasDetras denominador) {
        return new PersonasDetras(Math.min(numerador.total, denominador.total - numerador.total), false);
    }
}
