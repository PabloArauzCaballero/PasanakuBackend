package bo.aportaya.auditoria.infraestructura;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/** Guarda en {@code auditoria.indicador_kpi} lo que cada servicio dueño calculo, tal cual llego. Solo agrega. */
@Component
public class IndicadorGuardadoRepositorio {

    private static final org.jooq.Name TABLA = DSL.name("auditoria", "indicador_kpi");
    private static final org.jooq.Name DEFINICION = DSL.name("auditoria", "definicion_indicador");
    private static final org.jooq.Field<Integer> CORRECCIONES = DSL.field("k.cantidad_correcciones", Integer.class);

    /** Lo que un servicio dueño calculo para un periodo cerrado. */
    public record Calculado(
            UUID definicionId,
            String codigo,
            String nombre,
            BigDecimal valor,
            String unidad,
            String periodo,
            long casos,
            Long personas,
            boolean esSaldo,
            BigDecimal margen,
            boolean soloLibro,
            boolean provisorio,
            OffsetDateTime calculadoEn) {}

    public record DefinicionVigente(UUID id, int minimoCasos) {}

    /**
     * La definicion vigente al INICIO del periodo: el numero queda atado a la version con que se calculo (CU-98 §6).
     */
    public Optional<DefinicionVigente> definicionVigente(
            DSLContext dsl, String codigo, OffsetDateTime inicioDelPeriodo) {
        return dsl.select(DSL.field("id", UUID.class), DSL.field("minimo_casos", Integer.class))
                .from(DSL.table(DEFINICION))
                .where(DSL.field("codigo").eq(codigo))
                .and(DSL.field("vigente_desde", OffsetDateTime.class).le(inicioDelPeriodo))
                .and(DSL.field("vigente_hasta")
                        .isNull()
                        .or(DSL.field("vigente_hasta", OffsetDateTime.class).gt(inicioDelPeriodo)))
                // Dos versiones desde la misma fecha: rige la mas nueva para todo lo que se calcule de ahora en mas.
                .orderBy(
                        DSL.field("vigente_desde").desc(),
                        DSL.length(DSL.field("version", String.class)).desc(),
                        DSL.field("version").desc())
                .limit(1)
                .fetchOptional(f -> new DefinicionVigente(f.value1(), f.value2()));
    }

    /** Lo ultimo guardado de un periodo GLOBAL, con esa definicion y esa unidad. */
    public record Guardado(
            UUID id,
            BigDecimal valor,
            long casos,
            int cantidadCorrecciones,
            OffsetDateTime calculadoEn,
            boolean retirado) {}

    public Optional<Guardado> ultimoGuardado(DSLContext dsl, Calculado c) {
        return dsl.select(
                        DSL.field("k.id", UUID.class),
                        DSL.field("k.valor", BigDecimal.class),
                        DSL.field("k.casos", Integer.class),
                        CORRECCIONES,
                        DSL.field("k.calculado_en", OffsetDateTime.class),
                        DSL.field(IndicadorSinValorRepositorio.RETIRADO))
                .from(DSL.table(TABLA).as("k"))
                .where(DSL.field("k.definicion_indicador_id", UUID.class).eq(c.definicionId()))
                .and(DSL.field("k.codigo", String.class).eq(c.codigo()))
                .and(DSL.field("k.dimension", String.class).eq("GLOBAL"))
                .and(DSL.field("k.periodo", String.class).eq(c.periodo()))
                .and(DSL.field("k.unidad", String.class).eq(c.unidad()))
                .orderBy(CORRECCIONES.desc())
                .limit(1)
                .fetchOptional(f -> new Guardado(
                        f.value1(),
                        f.value2(),
                        f.value3() == null ? 0 : f.value3(),
                        f.value4(),
                        f.value5(),
                        f.value6()));
    }

    /**
     * Guarda un valor GLOBAL sin pisar ninguno: la tabla es append-only y la unicidad (codigo, dimension, periodo,
     * definicion, unidad, correcciones) es del modelo. Repetirla es un error, no un caso: quien llama tiene el turno del codigo.
     */
    public UUID guardar(DSLContext dsl, Calculado c, int cantidadCorrecciones) {
        return dsl.insertInto(DSL.table(TABLA))
                .set(DSL.field("definicion_indicador_id", UUID.class), c.definicionId())
                .set(DSL.field("codigo", String.class), c.codigo())
                .set(DSL.field("nombre", String.class), c.nombre())
                .set(DSL.field("valor", BigDecimal.class), c.valor())
                .set(DSL.field("unidad", String.class), c.unidad())
                .set(DSL.field("dimension", String.class), "GLOBAL")
                .set(DSL.field("periodo", String.class), c.periodo())
                .set(DSL.field("provisorio", Boolean.class), c.provisorio())
                .set(DSL.field("casos", Integer.class), Math.toIntExact(c.casos()))
                .set(DSL.field("personas", Integer.class), c.personas() == null ? null : Math.toIntExact(c.personas()))
                .set(DSL.field("es_saldo", Boolean.class), c.esSaldo())
                .set(DSL.field("margen", BigDecimal.class), c.margen())
                .set(DSL.field("solo_libro", Boolean.class), c.soloLibro())
                .set(DSL.field("cantidad_correcciones", Integer.class), cantidadCorrecciones)
                .set(DSL.field("calculado_en", OffsetDateTime.class), c.calculadoEn())
                .returningResult(DSL.field("id", UUID.class))
                .fetchSingle()
                .value1();
    }
}
