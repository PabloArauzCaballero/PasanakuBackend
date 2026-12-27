package bo.aportaya.erp.infraestructura;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Repository;

/** Las ordenes de compra de CU-102, y lo que CU-103 lleva facturado contra cada una. */
@Repository
public class OrdenesDeCompraRepositorio {

    public UUID crearOrden(
            DSLContext dsl,
            UUID terceroId,
            UUID centroCostoId,
            String numero,
            String descripcion,
            BigDecimal monto,
            String moneda,
            UUID creadaPor) {

        UUID id = UUID.randomUUID();
        dsl.insertInto(DSL.table(DSL.name("erp", "orden_compra")))
                .set(DSL.field("id", UUID.class), id)
                .set(DSL.field("tercero_comercial_id", UUID.class), terceroId)
                .set(DSL.field("centro_costo_id", UUID.class), centroCostoId)
                .set(DSL.field("numero", String.class), numero)
                .set(DSL.field("descripcion", String.class), descripcion)
                .set(DSL.field("monto_total", BigDecimal.class), monto)
                .set(DSL.field("moneda", String.class), moneda)
                // Nace en BORRADOR: aprobar es un acto separado, con firma.
                .set(DSL.field("estado", String.class), "BORRADOR")
                .set(DSL.field("creada_por", UUID.class), creadaPor)
                .execute();
        return id;
    }

    public boolean aprobarOrden(DSLContext dsl, UUID ordenId, UUID aprobadaPor) {
        return dsl.update(DSL.table(DSL.name("erp", "orden_compra")))
                        .set(DSL.field("estado", String.class), "APROBADA")
                        .set(DSL.field("aprobada_por", UUID.class), aprobadaPor)
                        .where(DSL.field("id", UUID.class)
                                .eq(ordenId)
                                .and(DSL.field("estado", String.class).eq("BORRADOR")))
                        .execute()
                == 1;
    }

    /**
     * La orden con su fila bloqueada. El bloqueo va ANTES de {@link #facturadoDeLaOrden}, para que dos facturas a la vez se
     * evaluen una detras de otra (R-CTB-13).
     */
    public Optional<Orden> ordenBloqueada(DSLContext dsl, UUID id) {
        return dsl.select(
                        DSL.field("id", UUID.class),
                        DSL.field("tercero_comercial_id", UUID.class),
                        DSL.field("monto_total", BigDecimal.class),
                        DSL.field("moneda", String.class),
                        DSL.field("estado", String.class),
                        DSL.field("erp.fn_ctb_autor('ORDEN', id)", UUID.class).as("creada_por"),
                        DSL.field("aprobada_por", UUID.class))
                .from(DSL.table(DSL.name("erp", "orden_compra")))
                .where(DSL.field("id", UUID.class).eq(id))
                .forUpdate()
                .fetchOptional(f -> new Orden(
                        f.get("id", UUID.class),
                        f.get("tercero_comercial_id", UUID.class),
                        f.get("monto_total", BigDecimal.class),
                        f.get("moneda", String.class),
                        f.get("estado", String.class),
                        f.get("creada_por", UUID.class),
                        f.get("aprobada_por", UUID.class)));
    }

    /** Lo ya facturado contra la orden, sin las anuladas. */
    public BigDecimal facturadoDeLaOrden(DSLContext dsl, UUID ordenId) {
        return dsl.select(DSL.coalesce(DSL.sum(DSL.field("monto", BigDecimal.class)), BigDecimal.ZERO)
                        .as("facturado"))
                .from(DSL.table(DSL.name("erp", "factura_proveedor")))
                .where(DSL.field("orden_compra_id", UUID.class)
                        .eq(ordenId)
                        .and(DSL.field("estado", String.class).ne("ANULADA"))
                        .and(DSL.condition("NOT erp.fn_ctb_anulado('FACTURA', id)")))
                .fetchOne(f -> f.get("facturado", BigDecimal.class));
    }

    public record Orden(
            UUID id,
            UUID terceroId,
            BigDecimal montoTotal,
            String moneda,
            String estado,
            UUID creadaPor,
            UUID aprobadaPor) {}
}
