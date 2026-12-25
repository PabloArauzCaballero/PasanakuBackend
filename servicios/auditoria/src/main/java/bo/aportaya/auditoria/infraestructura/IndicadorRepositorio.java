package bo.aportaya.auditoria.infraestructura;

import bo.aportaya.auditoria.dominio.Publico;
import bo.aportaya.plataforma.dominio.Moneda;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/**
 * Lee {@code auditoria.indicador_kpi}, y guarda lo que los servicios dueños calcularon.
 *
 * <p>El valor lo calcula el servicio dueño del dato y llega por evento ({@code <modulo>.indicador_calculado}); aca
 * solo se guarda tal cual. **El tablero publica, no calcula** — si publicara calculando, habria dos lugares donde
 * nace el mismo numero, y entonces hay dos numeros.
 */
@Component
public class IndicadorRepositorio {

    private static final org.jooq.Name TABLA = DSL.name("auditoria", "indicador_kpi");
    private static final org.jooq.Name DEFINICION = DSL.name("auditoria", "definicion_indicador");

    private static final org.jooq.Field<String> UNIDAD = DSL.field("k.unidad", String.class);
    private static final org.jooq.Field<Integer> CORRECCIONES = DSL.field("k.cantidad_correcciones", Integer.class);

    /** Un indicador tal como quedo guardado, con la definicion que lo explica. */
    public record Fila(
            String codigo,
            String nombre,
            BigDecimal valor,
            String unidad,
            Optional<BigDecimal> meta,
            Optional<BigDecimal> variacion,
            boolean provisorio,
            Optional<Integer> casos,
            Optional<Integer> personas,
            boolean visible,
            String familia,
            String duenoFamilia,
            String sentidoMeta,
            String definicionVersion,
            int minimoCasos,
            int cantidadCorrecciones,
            OffsetDateTime calculadoEn) {}

    /** Un valor guardado, si ese publico lo puede ver, y con que se puede comparar. */
    public record PuntoDeSerie(String periodo, BigDecimal valor, String definicionVersion, boolean visible) {}

    /**
     * Los indicadores del periodo. Se ordenan por codigo y no por valor: el orden del
     * tablero tiene que ser estable entre visitas, o dos personas mirando la misma
     * pantalla discuten sobre filas distintas.
     */
    public List<Fila> delPeriodo(DSLContext dsl, String periodo, String dimension, UUID dimensionId, Publico publico) {
        // La union es interna a proposito: un indicador sin definicion vigente NO se
        // publica. CU-98 pone la definicion escrita como precondicion, y una fila que
        // se cuela sin ella es un numero que nadie sabe interpretar.
        List<Fila> filas = dsl.select(
                        DSL.field("k.codigo", String.class).as("codigo"),
                        DSL.field("k.nombre", String.class).as("nombre"),
                        DSL.field("k.valor", BigDecimal.class).as("valor"),
                        UNIDAD.as("unidad"),
                        DSL.field("k.meta", BigDecimal.class).as("meta"),
                        DSL.field("k.variacion_periodo_anterior", BigDecimal.class)
                                .as("variacion_periodo_anterior"),
                        DSL.field("k.provisorio", Boolean.class).as("provisorio"),
                        DSL.field("k.casos", Integer.class).as("casos"),
                        DSL.field("k.personas", Integer.class).as("personas"),
                        visiblePara(publico).as("visible"),
                        DSL.field("d.familia", String.class).as("familia"),
                        DSL.field("d.dueno_familia", String.class).as("dueno_familia"),
                        DSL.field("d.sentido_meta", String.class).as("sentido_meta"),
                        DSL.field("d.version", String.class).as("version"),
                        DSL.field("d.minimo_casos", Integer.class).as("minimo_casos"),
                        CORRECCIONES.as("cantidad_correcciones"),
                        DSL.field("k.calculado_en", OffsetDateTime.class).as("calculado_en"))
                // La tabla es append-only: un indicador recalculado o corregido deja fila
                // nueva. Se publica la ULTIMA por codigo y unidad —un importe tiene una fila por
                // moneda—, y las anteriores siguen ahi para explicar el corte.
                .distinctOn(DSL.field("k.codigo"), UNIDAD)
                .from(DSL.table(TABLA).as("k"))
                .join(DSL.table(DEFINICION).as("d"))
                .on(DSL.field("k.definicion_indicador_id").eq(DSL.field("d.id")))
                .where(DSL.field("k.periodo").eq(periodo))
                .and(DSL.field("k.dimension").eq(dimension))
                .and(condicionDeDimension(dimensionId))
                .orderBy(
                        DSL.field("k.codigo").asc(),
                        UNIDAD.asc(),
                        DSL.field("k.calculado_en").desc(),
                        CORRECCIONES.desc())
                .fetch()
                .map(IndicadorRepositorio::aFila);
        return soloLaVersionMasNueva(filas);
    }

    /** Si al cambiar la formula cambio la unidad, la fila de la version vieja no es otra moneda: es el numero viejo. */
    private static List<Fila> soloLaVersionMasNueva(List<Fila> filas) {
        Map<String, Fila> ultima = new HashMap<>();
        filas.forEach(f -> ultima.merge(f.codigo(), f, (a, b) -> b.calculadoEn().isAfter(a.calculadoEn()) ? b : a));
        return filas.stream()
                .filter(f -> f.definicionVersion().equals(ultima.get(f.codigo()).definicionVersion()))
                .toList();
    }

    /**
     * La serie de un indicador: los periodos anteriores al pedido, del mas viejo al
     * mas nuevo. Un punto por periodo: si se calculo con varias versiones de la definicion,
     * la de {@code version}; si esa no esta, la ultima calculada.
     *
     * <p>Se compara `periodo` como texto a proposito. El formato es AAAA, AAAA-MM o
     * AAAA-MM-DD, y en los tres el orden lexicografico coincide con el cronologico —
     * que es exactamente por lo que se eligio ese formato. Coincide DENTRO de una
     * granularidad: la tabla guarda dias, meses y años juntos, y «2026-10-31» es menor
     * que «2026-11», asi que ademas se exige el mismo largo.
     */
    public List<PuntoDeSerie> serieDe(
            DSLContext dsl,
            String codigo,
            String dimension,
            UUID dimensionId,
            String hastaPeriodo,
            String version,
            String unidad,
            int cuantos,
            Publico publico) {
        if (cuantos <= 0) {
            return List.of();
        }
        var periodo = DSL.field("k.periodo", String.class);
        var laPedidaPrimero =
                DSL.when(DSL.field("d.version", String.class).eq(version), 0).otherwise(1);
        List<PuntoDeSerie> descendente = dsl.select(
                        periodo.as("periodo"),
                        DSL.field("k.valor", BigDecimal.class).as("valor"),
                        DSL.field("d.version", String.class).as("version"),
                        visiblePara(publico).as("visible"))
                .distinctOn(periodo)
                .from(DSL.table(TABLA).as("k"))
                .join(DSL.table(DEFINICION).as("d"))
                .on(DSL.field("k.definicion_indicador_id").eq(DSL.field("d.id")))
                .where(DSL.field("k.codigo").eq(codigo))
                .and(DSL.field("k.dimension").eq(dimension))
                .and(condicionDeDimension(dimensionId))
                .and(UNIDAD.eq(unidad))
                .and(periodo.lessThan(hastaPeriodo))
                .and(DSL.length(periodo).eq(hastaPeriodo.length()))
                .orderBy(
                        periodo.desc(),
                        laPedidaPrimero.asc(),
                        DSL.field("k.calculado_en").desc(),
                        CORRECCIONES.desc())
                .limit(cuantos)
                .fetch()
                .map(f -> new PuntoDeSerie(
                        f.get("periodo", String.class),
                        f.get("valor", BigDecimal.class),
                        f.get("version", String.class),
                        f.get("visible", Boolean.class)));

        return descendente.reversed();
    }

    /** El valor guardado mas reciente anterior al periodo, si existe. Puede no ser el inmediato: lo dice su periodo. */
    public Optional<PuntoDeSerie> anteriorA(
            DSLContext dsl,
            String codigo,
            String dimension,
            UUID dimensionId,
            String periodo,
            String version,
            String unidad,
            Publico publico) {
        return serieDe(dsl, codigo, dimension, dimensionId, periodo, version, unidad, 1, publico).stream()
                .findFirst();
    }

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
                .orderBy(DSL.field("vigente_desde").desc())
                .limit(1)
                .fetchOptional(f -> new DefinicionVigente(f.value1(), f.value2()));
    }

    /** Lo ultimo guardado de un periodo GLOBAL, con esa definicion y esa unidad. */
    public record Guardado(UUID id, BigDecimal valor, long casos, int cantidadCorrecciones) {}

    public Optional<Guardado> ultimoGuardado(DSLContext dsl, Calculado c) {
        return dsl.select(
                        DSL.field("k.id", UUID.class),
                        DSL.field("k.valor", BigDecimal.class),
                        DSL.field("k.casos", Integer.class),
                        CORRECCIONES)
                .from(DSL.table(TABLA).as("k"))
                .where(DSL.field("k.definicion_indicador_id", UUID.class).eq(c.definicionId()))
                .and(DSL.field("k.codigo", String.class).eq(c.codigo()))
                .and(DSL.field("k.dimension", String.class).eq("GLOBAL"))
                .and(DSL.field("k.periodo", String.class).eq(c.periodo()))
                .and(UNIDAD.eq(c.unidad()))
                .orderBy(CORRECCIONES.desc())
                .limit(1)
                .fetchOptional(
                        f -> new Guardado(f.value1(), f.value2(), f.value3() == null ? 0 : f.value3(), f.value4()));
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
                .set(DSL.field("cantidad_correcciones", Integer.class), cantidadCorrecciones)
                .set(DSL.field("calculado_en", OffsetDateTime.class), c.calculadoEn())
                .returningResult(DSL.field("id", UUID.class))
                .fetchSingle()
                .value1();
    }

    /**
     * `dimension_id` es nulo en GLOBAL. Con `eq(null)` jOOQ produce `= NULL`, que en
     * SQL no es falso ni verdadero: no devuelve nada. Tiene que ser `IS NULL`.
     */
    private static org.jooq.Condition condicionDeDimension(UUID dimensionId) {
        return dimensionId == null
                ? DSL.field("dimension_id").isNull()
                : DSL.field("dimension_id").eq(dimensionId);
    }

    /** La decision ya esta tomada, al guardar: aca solo se lee. Un indicador sin minimo (una cantidad total) se ve siempre. */
    private static org.jooq.Field<Boolean> visiblePara(Publico publico) {
        return DSL.field(DSL.field("d.minimo_casos", Integer.class)
                .le(0)
                .or(DSL.exists(DSL.selectOne()
                        .from(DSL.table(DSL.name("auditoria", "indicador_visible"))
                                .as("v"))
                        .where(DSL.field("v.indicador_kpi_id").eq(DSL.field("k.id")))
                        .and(DSL.field("v.publico", String.class).eq(publico.name())))));
    }

    /** La unidad de un importe es su moneda. */
    public static boolean esImporte(String unidad) {
        return Arrays.stream(Moneda.values()).anyMatch(m -> m.name().equals(unidad));
    }

    private static Fila aFila(Record f) {
        return new Fila(
                f.get("codigo", String.class),
                f.get("nombre", String.class),
                f.get("valor", BigDecimal.class),
                f.get("unidad", String.class),
                Optional.ofNullable(f.get("meta", BigDecimal.class)),
                Optional.ofNullable(f.get("variacion_periodo_anterior", BigDecimal.class)),
                Boolean.TRUE.equals(f.get("provisorio", Boolean.class)),
                Optional.ofNullable(f.get("casos", Integer.class)),
                Optional.ofNullable(f.get("personas", Integer.class)),
                f.get("visible", Boolean.class),
                f.get("familia", String.class),
                f.get("dueno_familia", String.class),
                f.get("sentido_meta", String.class),
                f.get("version", String.class),
                f.get("minimo_casos", Integer.class),
                f.get("cantidad_correcciones", Integer.class),
                f.get("calculado_en", OffsetDateTime.class));
    }
}
