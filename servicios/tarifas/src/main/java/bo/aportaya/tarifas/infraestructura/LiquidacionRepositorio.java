package bo.aportaya.tarifas.infraestructura;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/** {@code liquidacion_ingresos}: el resultado del mes, reproducible desde los devengos. */
@Component
public class LiquidacionRepositorio {

    /**
     * La liquidacion ya cerrada del periodo en esa moneda (P-27: una por moneda; clave natural (periodo, moneda)). Una
     * fila con moneda NULL —mes sin movimientos o cerrado antes de que existiera la columna— es el mes entero ya
     * cerrado y se devuelve para cualquier moneda: no se inventa la moneda que no se guardo.
     */
    public Optional<Liquidacion> delPeriodo(DSLContext dsl, String periodo, String moneda) {
        return dsl.select(
                        DSL.field("id", UUID.class),
                        DSL.field("estado", String.class),
                        DSL.field("total_cobrado", BigDecimal.class),
                        DSL.field("ingreso_neto", BigDecimal.class),
                        DSL.field("moneda", String.class))
                .from(DSL.table(DSL.name("tarifas", "liquidacion_ingresos")))
                .where(DSL.field("periodo", String.class).eq(periodo))
                .and(DSL.field("moneda", String.class)
                        .isNull()
                        .or(DSL.field("moneda", String.class).isNotDistinctFrom(DSL.val(moneda, String.class))))
                .orderBy(DSL.field("moneda", String.class).asc().nullsFirst())
                .limit(1)
                .fetchOptional(f -> new Liquidacion(
                        f.get("id", UUID.class),
                        f.get("estado", String.class),
                        f.get("total_cobrado", BigDecimal.class),
                        f.get("ingreso_neto", BigDecimal.class),
                        f.get("moneda", String.class)));
    }

    /**
     * Consolida el periodo en UNA sola sentencia: las monedas del mes, los totales de los devengos y el costo de
     * proveedores salen de la misma foto de la base.
     *
     * <p>R7-25 (EJEC-7b): con READ COMMITTED cada sentencia ve su propia foto. Cuando las monedas, el consolidado y
     * el costo de proveedores eran tres lecturas, un costo en otra moneda confirmado entre ellas entraba en una suma
     * y no en el control de monedas: la liquidacion quedaba en BOB con USD adentro (regla 91.1.2). En una sentencia
     * (los CTE comparten la foto) lo que se ve en una suma se ve tambien en la lista de monedas, y viceversa.
     *
     * <p>P-27 (Pablo, 2026-12-02): un mes con dos monedas se liquida POR SEPARADO. {@code moneda} elige la
     * liquidacion: los totales y el costo salen solo de los devengos, cargos y costos de esa moneda (las devoluciones
     * siguen a su devengo). Las monedas del mes se listan SIEMPRE todas, sin filtro, para que el caso de uso sepa si
     * la moneda pedida esta en el mes y si un pedido sin moneda es ambiguo. {@code moneda} null: sin filtro (mes de
     * una sola moneda o vacio; con mas de una, las sumas NO son un total y el caso de uso rechaza antes de escribir).
     *
     * <p>Monedas: las de las tres fuentes que entran al consolidado y al ingreso neto —los devengos del periodo, sus
     * cargos cobrados y los costos de proveedores del periodo—. Las devoluciones no tienen columna de moneda: son de
     * un devengo y estan en la suya. Mas de una moneda: las sumas de abajo NO son un total; el caso de uso rechaza con
     * AP-CU35-06 antes de escribir. Vacia, el mes no tuvo movimientos.
     *
     * <p>Criterio devengado: se agrupa por {@code periodo_contable}, que es el mes del hecho, no el del cobro. Lo
     * cobrado y lo devuelto **se suman de los cargos y las devoluciones**, no de la columna {@code estado}: el
     * devengo es append-only y esa columna guarda el estado al devengar, no el de hoy.
     */
    public Consolidado consolidar(DSLContext dsl, String periodo, String moneda) {
        var fila = dsl.fetchOne(
                """
                WITH monedas AS (
                    SELECT string_agg(m.moneda::text, ',' ORDER BY m.moneda::text) AS lista FROM (
                        SELECT d.moneda
                          FROM tarifas.devengo_comision d
                         WHERE d.periodo_contable = ?
                        UNION
                        SELECT c.moneda
                          FROM tarifas.cargo_comision c
                          JOIN tarifas.devengo_comision d ON d.id = c.devengo_id
                         WHERE d.periodo_contable = ? AND c.estado = 'COBRADO'
                        UNION
                        SELECT p.moneda
                          FROM tarifas.costo_proveedor_operacion p
                         WHERE p.periodo = ?) m),
                consolidado AS (
                    SELECT
                      COALESCE(SUM(d.monto_total), 0)                                    AS devengado,
                      COALESCE(SUM(c.cobrado), 0)                                        AS cobrado,
                      0::numeric                                                         AS exonerado, -- D21: ya no hay exenciones
                      COALESCE(SUM(v.devuelto), 0)                                       AS devuelto,
                      COALESCE(SUM(d.monto_total) FILTER (
                          WHERE cpc.id IS NOT NULL AND COALESCE(c.cobrado, 0) = 0), 0)   AS incobrable,
                      COALESCE(SUM(d.monto_impuesto), 0)                                 AS impuestos,
                      count(*)::int                                                      AS operaciones
                      FROM tarifas.devengo_comision d
                      LEFT JOIN LATERAL (
                          SELECT COALESCE(SUM(monto_cobrado), 0) AS cobrado
                            FROM tarifas.cargo_comision
                           WHERE devengo_id = d.id AND estado = 'COBRADO'
                             AND (CAST(? AS text) IS NULL OR moneda::text = ?)) c ON true
                      LEFT JOIN LATERAL (
                          SELECT COALESCE(SUM(monto_devuelto), 0) AS devuelto
                            FROM tarifas.devolucion_comision
                           WHERE devengo_id = d.id AND estado = 'EJECUTADA') v ON true
                      LEFT JOIN tarifas.cuenta_por_cobrar_comision cpc ON cpc.devengo_id = d.id
                     WHERE d.periodo_contable = ?
                       AND (CAST(? AS text) IS NULL OR d.moneda::text = ?)),
                costo AS (
                    SELECT COALESCE(SUM(costo_total), 0) AS costo_proveedores
                      FROM tarifas.costo_proveedor_operacion
                     WHERE periodo = ?
                       AND (CAST(? AS text) IS NULL OR moneda::text = ?))
                SELECT consolidado.*, costo.costo_proveedores, monedas.lista AS monedas
                  FROM consolidado, costo, monedas
                """,
                periodo,
                periodo,
                periodo,
                moneda,
                moneda,
                periodo,
                moneda,
                moneda,
                periodo,
                moneda,
                moneda);
        String lista = fila.get("monedas", String.class);
        List<String> monedas = lista == null ? List.of() : List.of(lista.split(","));
        return new Consolidado(
                fila.get("devengado", BigDecimal.class),
                fila.get("cobrado", BigDecimal.class),
                fila.get("exonerado", BigDecimal.class),
                fila.get("devuelto", BigDecimal.class),
                fila.get("incobrable", BigDecimal.class),
                fila.get("impuestos", BigDecimal.class),
                fila.get("operaciones", Integer.class),
                fila.get("costo_proveedores", BigDecimal.class),
                monedas,
                moneda != null && monedas.contains(moneda) ? moneda : null);
    }

    /**
     * Inserta la liquidacion cerrada. Vacio si la base ya tiene la de ese (periodo, moneda) —o el mes vacio que lo
     * cubre—: lo escribio un cierre concurrente que gano la carrera (R7-33). {@code ON CONFLICT DO NOTHING} sin
     * objetivo cubre el indice unico y la exclusion; la invariante la sigue decidiendo la base (regla 91.2.4).
     */
    public Optional<UUID> cerrar(
            DSLContext dsl,
            String periodo,
            LocalDate desde,
            LocalDate hasta,
            Consolidado consolidado,
            String estado,
            UUID cerradaPor,
            OffsetDateTime ahora) {

        // Regla 91.1.2, en la escritura: un consolidado sin filtrar de un mes con mas de una moneda no es un total y
        // no se guarda. El caso de uso ya lo rechazo con AP-CU35-06; si alguien llama sin pasar por el, falla aca.
        if (consolidado.moneda() == null && consolidado.monedas().size() > 1) {
            throw new IllegalStateException("El periodo " + periodo + " trae mas de una moneda: no se liquida.");
        }
        UUID id = UUID.randomUUID();
        int insertadas = dsl.insertInto(DSL.table(DSL.name("tarifas", "liquidacion_ingresos")))
                .set(DSL.field("id", UUID.class), id)
                .set(DSL.field("periodo", String.class), periodo)
                .set(DSL.field("fecha_inicio", LocalDate.class), desde)
                .set(DSL.field("fecha_fin", LocalDate.class), hasta)
                .set(DSL.field("total_devengado", BigDecimal.class), consolidado.devengado())
                .set(DSL.field("total_cobrado", BigDecimal.class), consolidado.cobrado())
                .set(DSL.field("total_exonerado", BigDecimal.class), consolidado.exonerado())
                .set(DSL.field("total_devuelto", BigDecimal.class), consolidado.devuelto())
                .set(DSL.field("total_incobrable", BigDecimal.class), consolidado.incobrable())
                .set(DSL.field("total_impuestos", BigDecimal.class), consolidado.impuestos())
                .set(DSL.field("total_costo_proveedores", BigDecimal.class), consolidado.costoProveedores())
                .set(DSL.field("cantidad_operaciones", Integer.class), consolidado.operaciones())
                .set(DSL.field("moneda", String.class), consolidado.moneda())
                .set(DSL.field("estado", String.class), estado)
                .set(DSL.field("cerrada_por", UUID.class), cerradaPor)
                .set(DSL.field("cerrada_en", OffsetDateTime.class), ahora)
                .onConflictDoNothing()
                .execute();
        return insertadas == 1 ? Optional.of(id) : Optional.empty();
    }

    public record Consolidado(
            BigDecimal devengado,
            BigDecimal cobrado,
            BigDecimal exonerado,
            BigDecimal devuelto,
            BigDecimal incobrable,
            BigDecimal impuestos,
            int operaciones,
            BigDecimal costoProveedores,
            /* Las monedas distintas del mes, ordenadas; vacia si no tuvo movimientos. */
            List<String> monedas,
            /* P-27: la moneda de los importes de arriba cuando se consolido filtrando por ella; null sin filtro. */
            String monedaFiltrada) {

        public Consolidado {
            monedas = List.copyOf(monedas);
        }

        /**
         * La moneda de los importes: la filtrada, o la unica del mes; null si no tuvo movimientos o si trae mas de una
         * y no se filtro (no hay UNA moneda).
         */
        public String moneda() {
            if (monedaFiltrada != null) {
                return monedaFiltrada;
            }
            return monedas.size() == 1 ? monedas.get(0) : null;
        }
    }

    /** {@code moneda} es null en un mes sin movimientos y en las liquidaciones cerradas antes de la columna. */
    public record Liquidacion(UUID id, String estado, BigDecimal totalCobrado, BigDecimal ingresoNeto, String moneda) {}
}
