package bo.aportaya.auditoria.infraestructura;

import java.time.OffsetDateTime;
import java.util.List;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/** {@code auditoria.indicador_sin_valor}: los huecos del tablero con su motivo. Nunca un cero. */
@Component
public class IndicadorSinValorRepositorio {

    private static final org.jooq.Name SIN_VALOR = DSL.name("auditoria", "indicador_sin_valor");
    private static final org.jooq.Name VALORES = DSL.name("auditoria", "indicador_kpi");
    private static final org.jooq.Name DEFINICION = DSL.name("auditoria", "definicion_indicador");

    /** Un periodo sin valor y su motivo. */
    public record SinValor(String codigo, String motivo, String familia, OffsetDateTime calculadoEn) {}

    /**
     * Guarda por que no hay valor. {@code SIN_HISTORIA} no pisa un motivo anterior: lo dice cualquier foto pedida unos dias
     * despues, y taparia el de verdad.
     */
    public void guardar(DSLContext dsl, String codigo, String periodo, String motivo, OffsetDateTime cuando) {
        dsl.query(
                        """
                        INSERT INTO auditoria.indicador_sin_valor AS s (codigo, periodo, motivo, calculado_en)
                        VALUES (?, ?, ?, CAST(? AS timestamptz))
                        ON CONFLICT (periodo, codigo) DO UPDATE
                           SET motivo = EXCLUDED.motivo, calculado_en = EXCLUDED.calculado_en
                         WHERE EXCLUDED.motivo <> 'SIN_HISTORIA'
                        """,
                        codigo,
                        periodo,
                        motivo,
                        cuando)
                .execute();
    }

    /** Los indicadores del catalogo vigente que no tienen valor en el periodo y se sabe por que. Con valor, manda el valor. */
    public List<SinValor> delPeriodo(DSLContext dsl, String periodo, OffsetDateTime inicioDelPeriodo) {
        return dsl.select(
                        DSL.field("s.codigo", String.class),
                        DSL.field("s.motivo", String.class),
                        DSL.field("d.familia", String.class),
                        DSL.field("s.calculado_en", OffsetDateTime.class))
                .from(DSL.table(SIN_VALOR).as("s"))
                .join(DSL.table(DEFINICION).as("d"))
                .on(DSL.field("d.codigo").eq(DSL.field("s.codigo")))
                .where(DSL.field("s.periodo", String.class).eq(periodo))
                .and(DSL.field("d.vigente_desde", OffsetDateTime.class).le(inicioDelPeriodo))
                .and(DSL.field("d.vigente_hasta")
                        .isNull()
                        .or(DSL.field("d.vigente_hasta", OffsetDateTime.class).gt(inicioDelPeriodo)))
                .andNotExists(DSL.selectOne()
                        .from(DSL.table(VALORES).as("k"))
                        .where(DSL.field("k.codigo").eq(DSL.field("s.codigo")))
                        .and(DSL.field("k.periodo").eq(DSL.field("s.periodo")))
                        .and(DSL.field("k.dimension", String.class).eq("GLOBAL")))
                .orderBy(DSL.field("s.codigo").asc())
                .fetch(f -> new SinValor(f.value1(), f.value2(), f.value3(), f.value4()));
    }
}
