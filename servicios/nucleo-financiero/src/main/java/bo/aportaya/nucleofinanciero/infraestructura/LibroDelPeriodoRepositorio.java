package bo.aportaya.nucleofinanciero.infraestructura;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/**
 * Los agregados del libro de un periodo contable, para que {@code erp} los pregunte por contrato en vez de sumar esta
 * base (H4.S5.M1, regla 98.1.1). Son las MISMAS sumas que {@code erp} hacia con su {@code JOIN} —debe y haber del
 * periodo, saldo por cuenta con el signo de su naturaleza— con una diferencia deliberada: todo se agrupa tambien por
 * moneda, porque sumar BOB con USD no es un total (regla 91.1.2).
 *
 * <p>Solo lectura. El libro lo escribe este servicio y nadie mas (invariante 12).
 */
@Component
public class LibroDelPeriodoRepositorio {

    private static final String ESQUEMA = "nucleo_financiero";

    /**
     * Los asientos del periodo, y los que nacieron sin el (anteriores al 2026-12-25, o escritos antes de que Contabilidad lo
     * abriera), ubicados por su fecha (R-CTB-20). Sin esto el cierre y el balance no los sumaban.
     */
    private static Condition delPeriodo(UUID periodoId) {
        return DSL.condition(
                "(a.periodo_contable_id = ? OR (a.periodo_contable_id IS NULL AND aportes.fn_ctb_periodo_de(a.fecha) = ?))",
                periodoId,
                periodoId);
    }

    /** Debe y haber del periodo, uno por moneda. Vacio si el periodo no tiene asientos. */
    public List<Total> totales(DSLContext dsl, UUID periodoId) {
        var a = DSL.table(DSL.name(ESQUEMA, "asiento_contable")).as("a");
        var m = DSL.table(DSL.name(ESQUEMA, "movimiento_contable")).as("m");
        return dsl.select(
                        DSL.field("m.moneda", String.class).as("moneda"),
                        DSL.sum(DSL.field("m.debe", BigDecimal.class)).as("debe"),
                        DSL.sum(DSL.field("m.haber", BigDecimal.class)).as("haber"))
                .from(m)
                .join(a)
                .on(DSL.field("a.id", UUID.class).eq(DSL.field("m.asiento_id", UUID.class)))
                .where(delPeriodo(periodoId))
                .groupBy(DSL.field("m.moneda"))
                .orderBy(DSL.field("m.moneda"))
                .fetch(f -> new Total(
                        f.get("moneda", String.class).strip(),
                        f.get("debe", BigDecimal.class),
                        f.get("haber", BigDecimal.class)));
    }

    /** El saldo de cada cuenta en el periodo: el signo lo da la naturaleza, no la resta cruda. */
    public List<Saldo> saldos(DSLContext dsl, UUID periodoId) {
        var a = DSL.table(DSL.name(ESQUEMA, "asiento_contable")).as("a");
        var m = DSL.table(DSL.name(ESQUEMA, "movimiento_contable")).as("m");
        var c = DSL.table(DSL.name(ESQUEMA, "cuenta_contable")).as("c");
        return dsl.select(
                        DSL.field("c.codigo", String.class).as("codigo"),
                        DSL.field("c.tipo", String.class).as("tipo"),
                        DSL.field("m.moneda", String.class).as("moneda"),
                        DSL.sum(DSL.when(
                                                DSL.field("c.naturaleza", String.class)
                                                        .eq("DEUDORA"),
                                                DSL.field("m.debe", BigDecimal.class)
                                                        .minus(DSL.field("m.haber", BigDecimal.class)))
                                        .otherwise(DSL.field("m.haber", BigDecimal.class)
                                                .minus(DSL.field("m.debe", BigDecimal.class))))
                                .as("saldo"))
                .from(m)
                .join(a)
                .on(DSL.field("a.id", UUID.class).eq(DSL.field("m.asiento_id", UUID.class)))
                .join(c)
                .on(DSL.field("c.id", UUID.class).eq(DSL.field("m.cuenta_id", UUID.class)))
                .where(delPeriodo(periodoId))
                .groupBy(DSL.field("c.codigo"), DSL.field("c.tipo"), DSL.field("c.naturaleza"), DSL.field("m.moneda"))
                .orderBy(DSL.field("c.codigo"), DSL.field("m.moneda"))
                .fetch(f -> new Saldo(
                        f.get("codigo", String.class),
                        f.get("tipo", String.class),
                        f.get("moneda", String.class).strip(),
                        f.get("saldo", BigDecimal.class)));
    }

    /** Las cuentas pedidas que existen, con su marca de movimiento o sumarizadora. */
    public List<Cuenta> cuentas(DSLContext dsl, Collection<UUID> ids) {
        return dsl.select(
                        DSL.field("id", UUID.class),
                        DSL.field("codigo", String.class),
                        DSL.field("es_cuenta_de_movimiento", Boolean.class))
                .from(DSL.table(DSL.name(ESQUEMA, "cuenta_contable")))
                .where(DSL.field("id", UUID.class).in(ids))
                .orderBy(DSL.field("codigo"), DSL.field("id"))
                .fetch(f -> new Cuenta(
                        f.get("id", UUID.class),
                        f.get("codigo", String.class),
                        f.get("es_cuenta_de_movimiento", Boolean.class)));
    }

    public record Total(String moneda, BigDecimal debe, BigDecimal haber) {}

    public record Saldo(String codigo, String tipo, String moneda, BigDecimal saldo) {}

    public record Cuenta(UUID id, String codigo, boolean esCuentaDeMovimiento) {}
}
