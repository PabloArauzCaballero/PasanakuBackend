package bo.aportaya.aportes.infraestructura;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/**
 * {@code aportes.orden_cobro}: la instrucción de cobro de una obligación (H3.S1.M1).
 *
 * <p>La idempotencia la ampara el índice único {@code uq_orden_cobro_idem (obligacion_id, clave_idempotencia)}: el
 * insert usa {@code ON CONFLICT DO NOTHING}, no un {@code SELECT} previo (regla 91.2.4). La precondición del pago va
 * en el {@code UPDATE} (regla 96.3.2): una orden vencida o ya terminal no cambia de estado.
 */
@Component
public class OrdenCobroRepositorio {

    public record Orden(
            UUID id,
            UUID obligacionId,
            UUID proveedorId,
            UUID usuarioPagadorId,
            BigDecimal monto,
            String moneda,
            String referenciaUnica,
            String estado,
            OffsetDateTime expiraEn,
            BigDecimal montoComision,
            UUID cotizacionComisionId) {

        /**
         * Lo que de la orden llega al pozo: el total del QR menos la linea de comision de Pasanaku (H3.S8.M3). La
         * comision nunca se resta de la cuota: se SUMA a ella para formar el total, y esta resta la deshace.
         */
        public BigDecimal cuota() {
            return monto.subtract(montoComision);
        }
    }

    /** La orden y la clave con que se pidio: con ella la pasarela vuelve a dar el mismo QR. */
    public record OrdenConClave(Orden orden, String clave) {}

    public Optional<OrdenConClave> conClave(DSLContext dsl, UUID obligacionId, String claveIdempotencia) {
        return porClave(dsl, obligacionId, claveIdempotencia).map(o -> new OrdenConClave(o, claveIdempotencia));
    }

    /** La orden mas nueva de la cuota que todavia admite pagos (no pagada, no anulada, sin vencer). */
    public Optional<OrdenConClave> abiertaDe(DSLContext dsl, UUID obligacionId, OffsetDateTime ahora) {
        var fila = dsl.select(DSL.field("clave_idempotencia", String.class))
                .from(DSL.table(DSL.name("aportes", "orden_cobro")))
                .where(DSL.field("obligacion_id", UUID.class).eq(obligacionId))
                .and(DSL.field("estado", String.class).in("GENERADA", "ENTREGADA", "ESCANEADA"))
                .and(DSL.field("expira_en", OffsetDateTime.class).gt(ahora))
                .orderBy(DSL.field("emitida_en").desc(), DSL.field("id").desc())
                .limit(1)
                .fetchOne();
        return Optional.ofNullable(fila)
                .flatMap(f -> conClave(dsl, obligacionId, f.get("clave_idempotencia", String.class)));
    }

    /**
     * Cierra las ordenes vivas de la cuota antes de emitir otra (R-BIL-66 admite una sola): la vencida que nadie marco sale
     * {@code EXPIRADA} y la que ya no sirve, {@code ANULADA}. Se llama con la cuota bloqueada.
     */
    public void cerrarVivas(DSLContext dsl, UUID obligacionId, OffsetDateTime ahora) {
        dsl.update(DSL.table(DSL.name("aportes", "orden_cobro")))
                .set(
                        DSL.field("estado", String.class),
                        DSL.when(DSL.field("expira_en", OffsetDateTime.class).le(ahora), "EXPIRADA")
                                .otherwise("ANULADA"))
                .where(DSL.field("obligacion_id", UUID.class).eq(obligacionId))
                .and(DSL.field("estado", String.class).in("GENERADA", "ENTREGADA", "ESCANEADA"))
                .execute();
    }

    /** Inserta la orden; si la clave ya existía para esa obligación devuelve {@code false} y no escribe nada. */
    public boolean insertarSiNueva(
            DSLContext dsl,
            UUID id,
            UUID obligacionId,
            UUID proveedorId,
            BigDecimal monto,
            String moneda,
            String referenciaUnica,
            OffsetDateTime emitidaEn,
            OffsetDateTime expiraEn,
            String claveIdempotencia,
            UUID usuarioPagadorId,
            BigDecimal montoComision,
            UUID cotizacionComisionId) {
        return dsl.insertInto(DSL.table(DSL.name("aportes", "orden_cobro")))
                        .set(DSL.field("id", UUID.class), id)
                        .set(DSL.field("obligacion_id", UUID.class), obligacionId)
                        .set(DSL.field("proveedor_id", UUID.class), proveedorId)
                        .set(DSL.field("monto_exacto", BigDecimal.class), monto)
                        .set(DSL.field("moneda", String.class), moneda)
                        .set(DSL.field("referencia_unica", String.class), referenciaUnica)
                        .set(DSL.field("estado", String.class), "GENERADA")
                        .set(DSL.field("emitida_en", OffsetDateTime.class), emitidaEn)
                        .set(DSL.field("expira_en", OffsetDateTime.class), expiraEn)
                        .set(DSL.field("clave_idempotencia", String.class), claveIdempotencia)
                        .set(DSL.field("usuario_pagador_id", UUID.class), usuarioPagadorId)
                        .set(DSL.field("monto_comision", BigDecimal.class), montoComision)
                        .set(DSL.field("cotizacion_comision_id", UUID.class), cotizacionComisionId)
                        .onConflictDoNothing()
                        .execute()
                == 1;
    }

    /** Dos emisiones simultaneas con la misma clave van de a una: la segunda encuentra la orden de la primera. */
    public void bloquearClave(DSLContext dsl, UUID obligacionId, String claveIdempotencia) {
        dsl.execute(
                "SELECT pg_advisory_xact_lock(hashtextextended(?, 0::bigint))",
                "orden_cobro|" + obligacionId + "|" + claveIdempotencia);
    }

    public Optional<Orden> porClave(DSLContext dsl, UUID obligacionId, String claveIdempotencia) {
        return una(dsl.select(columnas())
                .from(DSL.table(DSL.name("aportes", "orden_cobro")))
                .where(DSL.field("obligacion_id", UUID.class).eq(obligacionId))
                .and(DSL.field("clave_idempotencia", String.class).eq(claveIdempotencia))
                .fetchOne());
    }

    public Optional<Orden> porReferencia(DSLContext dsl, String referenciaUnica) {
        return una(dsl.select(columnas())
                .from(DSL.table(DSL.name("aportes", "orden_cobro")))
                .where(DSL.field("referencia_unica", String.class).eq(referenciaUnica))
                .fetchOne());
    }

    public Optional<Orden> porId(DSLContext dsl, UUID id) {
        return una(dsl.select(columnas())
                .from(DSL.table(DSL.name("aportes", "orden_cobro")))
                .where(DSL.field("id", UUID.class).eq(id))
                .fetchOne());
    }

    /**
     * Marca la orden PAGADA, tambien si ya vencio: la vigencia limita cuando se puede EMPEZAR a pagar, no si la plata que
     * entro cuenta. {@code false} = ya estaba pagada.
     */
    public boolean marcarPagada(DSLContext dsl, UUID id) {
        return dsl.update(DSL.table(DSL.name("aportes", "orden_cobro")))
                        .set(DSL.field("estado", String.class), "PAGADA")
                        .where(DSL.field("id", UUID.class).eq(id))
                        .and(DSL.field("estado", String.class).ne("PAGADA"))
                        .execute()
                == 1;
    }

    /** Pasa a EXPIRADA las órdenes abiertas que ya vencieron; devuelve cuántas. */
    public int expirarVencidas(DSLContext dsl, OffsetDateTime ahora) {
        return dsl.update(DSL.table(DSL.name("aportes", "orden_cobro")))
                .set(DSL.field("estado", String.class), "EXPIRADA")
                .where(DSL.field("estado", String.class).in("GENERADA", "ENTREGADA", "ESCANEADA"))
                .and(DSL.field("expira_en", OffsetDateTime.class).le(ahora))
                .execute();
    }

    private static org.jooq.SelectField<?>[] columnas() {
        return new org.jooq.SelectField<?>[] {
            DSL.field("id", UUID.class),
            DSL.field("obligacion_id", UUID.class),
            DSL.field("proveedor_id", UUID.class),
            DSL.field("usuario_pagador_id", UUID.class),
            DSL.field("monto_exacto", BigDecimal.class),
            DSL.field("moneda", String.class),
            DSL.field("referencia_unica", String.class),
            DSL.field("estado", String.class),
            DSL.field("expira_en", OffsetDateTime.class),
            DSL.field("monto_comision", BigDecimal.class),
            DSL.field("cotizacion_comision_id", UUID.class)
        };
    }

    private static Optional<Orden> una(Record f) {
        if (f == null) {
            return Optional.empty();
        }
        return Optional.of(new Orden(
                f.get("id", UUID.class),
                f.get("obligacion_id", UUID.class),
                f.get("proveedor_id", UUID.class),
                f.get("usuario_pagador_id", UUID.class),
                f.get("monto_exacto", BigDecimal.class),
                f.get("moneda", String.class),
                f.get("referencia_unica", String.class),
                f.get("estado", String.class),
                f.get("expira_en", OffsetDateTime.class),
                f.get("monto_comision", BigDecimal.class),
                f.get("cotizacion_comision_id", UUID.class)));
    }
}
