package bo.aportaya.auditoria.infraestructura;

import bo.aportaya.auditoria.dominio.PublicacionParaLasAreas;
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
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.Field;
import org.jooq.Record;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/**
 * Lee {@code auditoria.indicador_kpi}. Lo guarda {@link IndicadorGuardadoRepositorio}.
 *
 * <p>El valor lo calcula el servicio dueño del dato y llega por evento ({@code <modulo>.indicador_calculado}); se
 * guarda tal cual. **El tablero publica, no calcula** — si publicara calculando, habria dos lugares donde
 * nace el mismo numero, y entonces hay dos numeros.
 */
@Component
public class IndicadorRepositorio {

    static final String[] MONEDAS =
            Arrays.stream(Moneda.values()).map(Enum::name).toArray(String[]::new);
    private static final org.jooq.Name TABLA = DSL.name("auditoria", "indicador_kpi");
    private static final org.jooq.Name DEFINICION = DSL.name("auditoria", "definicion_indicador");
    private static final org.jooq.Field<String> UNIDAD = DSL.field("k.unidad", String.class);
    private static final org.jooq.Field<Integer> CORRECCIONES = DSL.field("k.cantidad_correcciones", Integer.class);
    private static final org.jooq.Name PUBLICADOS = DSL.name("auditoria", "indicador_publicado");
    private static final Condition PUBLICADO = DSL.field("p.id").isNotNull();
    private static final Condition ES_SU_PUBLICACION = DSL.field("p.codigo")
            .eq(DSL.field("k.codigo"))
            .and(DSL.field("p.unidad").eq(DSL.field("k.unidad")))
            .and(DSL.field("p.periodo").eq(DSL.field("k.periodo")))
            .and(DSL.field("k.dimension", String.class).eq("GLOBAL"));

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
            Optional<BigDecimal> margen,
            boolean soloLibro,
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
                        loQueVe(publico, "valor", BigDecimal.class).as("valor"),
                        UNIDAD.as("unidad"),
                        DSL.field("k.meta", BigDecimal.class).as("meta"),
                        DSL.when(directo(publico), DSL.field("k.variacion_periodo_anterior", BigDecimal.class))
                                .as("variacion_periodo_anterior"),
                        DSL.field("k.provisorio", Boolean.class).as("provisorio"),
                        loQueVe(publico, "casos", Integer.class).as("casos"),
                        DSL.field("k.personas", Integer.class).as("personas"),
                        DSL.field("k.margen", BigDecimal.class).as("margen"),
                        DSL.field("k.solo_libro", Boolean.class).as("solo_libro"),
                        DSL.field(directo(publico).or(PUBLICADO)).as("visible"),
                        DSL.field("d.familia", String.class).as("familia"),
                        DSL.field("d.dueno_familia", String.class).as("dueno_familia"),
                        DSL.field("d.sentido_meta", String.class).as("sentido_meta"),
                        DSL.field("d.version", String.class).as("version"),
                        DSL.field("d.minimo_casos", Integer.class).as("minimo_casos"),
                        DSL.when(directo(publico), CORRECCIONES).otherwise(0).as("cantidad_correcciones"),
                        DSL.when(directo(publico), DSL.field("k.calculado_en", OffsetDateTime.class))
                                .otherwise(DSL.coalesce(
                                        DSL.field("p.publicado_en", OffsetDateTime.class),
                                        DSL.field("k.calculado_en", OffsetDateTime.class)))
                                .as("calculado_en"))
                // La tabla es append-only: un indicador recalculado o corregido deja fila
                // nueva. Se publica la ULTIMA por codigo y unidad —un importe tiene una fila por
                // moneda—, y las anteriores siguen ahi para explicar el corte.
                .distinctOn(DSL.field("k.codigo"), UNIDAD)
                .from(DSL.table(TABLA).as("k"))
                .join(DSL.table(DEFINICION).as("dk"))
                .on(DSL.field("dk.id").eq(DSL.field("k.definicion_indicador_id")))
                .leftJoin(DSL.table(PUBLICADOS).as("p"))
                .on(ES_SU_PUBLICACION)
                .join(DSL.table(DEFINICION).as("d"))
                .on(DSL.field("d.id", UUID.class).eq(definicionQueVe(publico)))
                .where(DSL.field("k.periodo").eq(periodo))
                .and(DSL.field("k.dimension").eq(dimension))
                .and(condicionDeDimension(dimensionId))
                .andNot(IndicadorSinValorRepositorio.RETIRADO.and(
                        directo(publico).or(DSL.not(PUBLICADO))))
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
                        loQueVe(publico, "valor", BigDecimal.class).as("valor"),
                        DSL.field("d.version", String.class).as("version"),
                        DSL.field(directo(publico).or(PUBLICADO)).as("visible"))
                .distinctOn(periodo)
                .from(DSL.table(TABLA).as("k"))
                .join(DSL.table(DEFINICION).as("dk"))
                .on(DSL.field("dk.id").eq(DSL.field("k.definicion_indicador_id")))
                .leftJoin(DSL.table(PUBLICADOS).as("p"))
                .on(ES_SU_PUBLICACION)
                .join(DSL.table(DEFINICION).as("d"))
                .on(DSL.field("d.id", UUID.class).eq(definicionQueVe(publico)))
                .where(DSL.field("k.codigo").eq(codigo))
                .and(DSL.field("k.dimension").eq(dimension))
                .and(condicionDeDimension(dimensionId))
                .andNot(IndicadorSinValorRepositorio.RETIRADO.and(
                        directo(publico).or(DSL.not(PUBLICADO))))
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

    /** El primer periodo de esa granularidad con un valor que ese publico puede ver. */
    public Optional<String> primerPeriodo(
            DSLContext dsl,
            String codigo,
            String dimension,
            UUID dimensionId,
            String unidad,
            int largo,
            Publico publico) {
        var periodo = DSL.field("k.periodo", String.class);
        return Optional.ofNullable(dsl.select(DSL.min(periodo))
                .from(DSL.table(TABLA).as("k"))
                .join(DSL.table(DEFINICION).as("dk"))
                .on(DSL.field("dk.id").eq(DSL.field("k.definicion_indicador_id")))
                .leftJoin(DSL.table(PUBLICADOS).as("p"))
                .on(ES_SU_PUBLICACION)
                .where(DSL.field("k.codigo").eq(codigo))
                .and(DSL.field("k.dimension").eq(dimension))
                .and(condicionDeDimension(dimensionId))
                .and(UNIDAD.eq(unidad))
                .and(DSL.length(periodo).eq(largo))
                .and(directo(publico).or(PUBLICADO))
                .andNot(IndicadorSinValorRepositorio.RETIRADO.and(directo(publico)))
                .fetchOne(0, String.class));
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

    /**
     * `dimension_id` es nulo en GLOBAL. Con `eq(null)` jOOQ produce `= NULL`, que en
     * SQL no es falso ni verdadero: no devuelve nada. Tiene que ser `IS NULL`.
     */
    private static org.jooq.Condition condicionDeDimension(UUID dimensionId) {
        return dimensionId == null
                ? DSL.field("dimension_id").isNull()
                : DSL.field("dimension_id").eq(dimensionId);
    }

    /** Lo que ese publico ve sin pasar por la publicacion de las areas. La regla es de {@link PublicacionParaLasAreas}. */
    private static Condition directo(Publico publico) {
        Condition directo = DSL.field("dk.minimo_casos", Integer.class).le(0);
        return publico == Publico.LIBRO
                ? directo.or(UNIDAD.in(MONEDAS)).or(DSL.field("k.solo_libro", Boolean.class))
                : directo;
    }

    /** El valor calculado, o el publicado: nunca el calculado a quien solo puede ver el publicado. */
    private static <T> Field<T> loQueVe(Publico publico, String columna, Class<T> tipo) {
        return DSL.when(directo(publico), DSL.field("k." + columna, tipo)).otherwise(DSL.field("p." + columna, tipo));
    }

    private static Field<UUID> definicionQueVe(Publico publico) {
        Field<UUID> calculada = DSL.field("k.definicion_indicador_id", UUID.class);
        return DSL.when(directo(publico), calculada)
                .otherwise(DSL.coalesce(DSL.field("p.definicion_indicador_id", UUID.class), calculada));
    }

    /** La unidad de un importe es su moneda. */
    public static boolean esImporte(String unidad) {
        return List.of(MONEDAS).contains(unidad);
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
                Optional.ofNullable(f.get("margen", BigDecimal.class)),
                f.get("solo_libro", Boolean.class),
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
