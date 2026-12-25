package bo.aportaya.plataforma.mensajeria;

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
 * @param esSaldo una foto al cierre: el valor del año es el de su ultimo mes, no la suma
 */
public record PersonasDetras(long total, boolean esSaldo) {

    /** @param quienes una columna {@code uuid}; las filas sin dueño conocido no se cuentan */
    public static PersonasDetras contar(DSLContext dsl, ResultQuery<? extends Record> quienes) {
        return new PersonasDetras(
                dsl.fetchSingle("SELECT count(DISTINCT quien) FROM ({0}) AS h (quien)", quienes)
                        .get(0, Long.class),
                false);
    }

    /** Es de una foto al cierre: aca se cuenta a quienes ENTRARON en el periodo y siguen, no a todos los que estan. */
    public PersonasDetras deUnSaldo() {
        return new PersonasDetras(total, true);
    }

    /**
     * Una tasa por su denominador da el numerador, y la resta da a los demas: 1 de 25 en mora habla de una persona, y 24 de 25
     * tambien. Tienen que ser bastantes los dos grupos.
     */
    public static PersonasDetras deTasa(PersonasDetras numerador, PersonasDetras denominador) {
        return new PersonasDetras(Math.min(numerador.total, denominador.total - numerador.total), false);
    }
}
