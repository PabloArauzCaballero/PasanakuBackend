package bo.aportaya.auditoria.infraestructura;

import java.time.OffsetDateTime;
import java.util.List;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/** {@code auditoria.indicador_sin_valor}: los huecos del tablero con su motivo. Nunca un cero. */
@Component
public class IndicadorSinValorRepositorio {

    private static final org.jooq.Name SIN_VALOR = DSL.name("auditoria", "indicador_sin_valor");
    private static final org.jooq.Name VALORES = DSL.name("auditoria", "indicador_kpi");
    private static final org.jooq.Name DEFINICION = DSL.name("auditoria", "definicion_indicador");

    private static final Condition ES_DEL_HUECO = DSL.field("k.codigo")
            .eq(DSL.field("s.codigo"))
            .and(DSL.field("k.periodo").eq(DSL.field("s.periodo")))
            .and(DSL.field("k.dimension", String.class).eq("GLOBAL"));

    /**
     * Un valor ya guardado del que su dueño dice, mas tarde, que no hubo nada: se reversaron todas las operaciones de ese dia.
     * Deja de mostrarse, y la fila queda.
     */
    static final Condition RETIRADO = DSL.exists(DSL.selectOne()
            .from(DSL.table(SIN_VALOR).as("s"))
            .where(DSL.field("s.codigo").eq(DSL.field("k.codigo")))
            .and(DSL.field("s.periodo").eq(DSL.field("k.periodo")))
            .and(DSL.field("k.dimension", String.class).eq("GLOBAL"))
            .and(DSL.field("s.reconstruible", Boolean.class).isTrue())
            .and(DSL.field("s.unidad").isNull().or(DSL.field("s.unidad").eq(DSL.field("k.unidad"))))
            .and(DSL.field("s.calculado_en").gt(DSL.field("k.calculado_en"))));

    /** Un periodo sin valor y su motivo. {@code corregido}: antes se habia publicado un valor. */
    public record SinValor(
            String codigo, String motivo, String duenoFamilia, OffsetDateTime calculadoEn, boolean corregido) {}

    /** Lo que informo el dueño. {@code unidad} nula: vale para todas las monedas. */
    public record Hueco(
            String codigo,
            String periodo,
            String unidad,
            String motivo,
            boolean reconstruible,
            OffsetDateTime calculadoEn) {}

    /**
     * Guarda por que no hay valor, si es lo mas nuevo que se calculo. {@code SIN_HISTORIA} no pisa un motivo anterior: lo dice
     * cualquier foto pedida unos dias despues, y taparia el de verdad.
     */
    public void guardar(DSLContext dsl, Hueco h) {
        dsl.query(
                        """
                        INSERT INTO auditoria.indicador_sin_valor AS s
                               (codigo, periodo, unidad, motivo, reconstruible, calculado_en)
                        VALUES (?, ?, ?, ?, ?, CAST(? AS timestamptz))
                        ON CONFLICT (periodo, unidad, codigo) DO UPDATE
                           SET motivo = EXCLUDED.motivo, reconstruible = EXCLUDED.reconstruible,
                               calculado_en = EXCLUDED.calculado_en
                         WHERE EXCLUDED.motivo <> 'SIN_HISTORIA' AND EXCLUDED.calculado_en >= s.calculado_en
                        """,
                        h.codigo(),
                        h.periodo(),
                        h.unidad(),
                        h.motivo(),
                        h.reconstruible(),
                        h.calculadoEn())
                .execute();
    }

    /** Los indicadores del catalogo vigente que no tienen valor en el periodo y se sabe por que. Con un valor vigente, manda el valor. */
    public List<SinValor> delPeriodo(DSLContext dsl, String periodo, OffsetDateTime inicioDelPeriodo) {
        return dsl.select(
                        DSL.field("s.codigo", String.class),
                        DSL.field("s.motivo", String.class),
                        DSL.field("d.dueno_familia", String.class),
                        DSL.field("s.calculado_en", OffsetDateTime.class),
                        DSL.field(DSL.exists(
                                DSL.selectOne().from(valoresDelHueco()).where(ES_DEL_HUECO))))
                .distinctOn(DSL.field("s.codigo"))
                .from(DSL.table(SIN_VALOR).as("s"))
                .join(DSL.table(DEFINICION).as("d"))
                .on(DSL.field("d.codigo").eq(DSL.field("s.codigo")))
                .where(DSL.field("s.periodo", String.class).eq(periodo))
                .and(DSL.field("d.vigente_desde", OffsetDateTime.class).le(inicioDelPeriodo))
                .and(DSL.field("d.vigente_hasta")
                        .isNull()
                        .or(DSL.field("d.vigente_hasta", OffsetDateTime.class).gt(inicioDelPeriodo)))
                .andNotExists(DSL.selectOne()
                        .from(valoresDelHueco())
                        .where(ES_DEL_HUECO)
                        .andNot(RETIRADO))
                .orderBy(
                        DSL.field("s.codigo").asc(), DSL.field("s.calculado_en").desc())
                .fetch(f -> new SinValor(f.value1(), f.value2(), f.value3(), f.value4(), f.value5()));
    }

    private static org.jooq.Table<?> valoresDelHueco() {
        return DSL.table(VALORES).as("k");
    }
}
