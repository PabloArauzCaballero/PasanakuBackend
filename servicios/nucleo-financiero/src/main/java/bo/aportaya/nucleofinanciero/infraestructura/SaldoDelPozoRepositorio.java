package bo.aportaya.nucleofinanciero.infraestructura;

import java.math.BigDecimal;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/**
 * El saldo de una cuenta del plan para un grupo, SEGUN EL MAYOR (regla 91.1.5): suma de {@code haber - debe} de los
 * movimientos de los asientos NO borrador del grupo, en una moneda (el contra-asiento de una reversa lleva estado
 * {@code REVERSADO} y cuenta: es lo que devuelve el saldo al punto de partida). Nunca lee la cache {@code cuenta_contable.saldo}.
 * Solo lectura: el mayor lo escribe este servicio y nadie mas.
 */
@Component
public class SaldoDelPozoRepositorio {

    private static final String ESQUEMA = "nucleo_financiero";

    public BigDecimal saldoAcreedor(DSLContext dsl, UUID grupoId, String codigoDeCuenta, String moneda) {
        var a = DSL.table(DSL.name(ESQUEMA, "asiento_contable")).as("a");
        var m = DSL.table(DSL.name(ESQUEMA, "movimiento_contable")).as("m");
        var c = DSL.table(DSL.name(ESQUEMA, "cuenta_contable")).as("c");
        BigDecimal suma = dsl.select(DSL.coalesce(
                        DSL.sum(DSL.field("m.haber", BigDecimal.class).minus(DSL.field("m.debe", BigDecimal.class))),
                        BigDecimal.ZERO))
                .from(a)
                .join(m)
                .on(DSL.field("m.asiento_id", UUID.class).eq(DSL.field("a.id", UUID.class)))
                .join(c)
                .on(DSL.field("c.id", UUID.class).eq(DSL.field("m.cuenta_id", UUID.class)))
                .where(DSL.field("a.grupo_id", UUID.class).eq(grupoId))
                .and(DSL.field("a.estado", String.class).ne("BORRADOR"))
                .and(DSL.field("c.codigo", String.class).eq(codigoDeCuenta))
                .and(DSL.field("m.moneda", String.class).eq(moneda))
                .fetchOne(0, BigDecimal.class);
        return suma == null ? BigDecimal.ZERO : suma;
    }
}
