package bo.aportaya.aportes.infraestructura;

import bo.aportaya.aportes.dominio.MotivoSinAplicar;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/** {@code aportes.pago_sin_aplicar} (R-BIL-41): lo recibido no se edita; sale de PENDIENTE una sola vez. */
@Component
public class PagoSinAplicarRepositorio {

    public static final String PENDIENTE = "PENDIENTE";
    public static final String APLICADO = "APLICADO";
    public static final String ANULADO = "ANULADO";

    private static final org.jooq.Table<Record> TABLA = DSL.table(DSL.name("aportes", "pago_sin_aplicar"));

    /** {@code monto} vacio: el aviso no traia un importe legible. {@code ordenId} vacio: la orden no existe. */
    public record PagoSinAplicar(
            UUID id,
            UUID proveedorId,
            Optional<UUID> ordenId,
            Optional<UUID> obligacionId,
            Optional<UUID> usuarioId,
            Optional<String> referencia,
            Optional<Dinero> monto,
            MotivoSinAplicar motivo,
            String estado,
            OffsetDateTime recibidoEn,
            Optional<OffsetDateTime> resueltoEn) {}

    public void insertar(DSLContext dsl, UUID webhookId, PagoSinAplicar p) {
        dsl.insertInto(TABLA)
                .set(DSL.field("id", UUID.class), p.id())
                .set(DSL.field("webhook_id", UUID.class), webhookId)
                .set(DSL.field("proveedor_id", UUID.class), p.proveedorId())
                .set(DSL.field("orden_cobro_id", UUID.class), p.ordenId().orElse(null))
                .set(DSL.field("obligacion_id", UUID.class), p.obligacionId().orElse(null))
                .set(DSL.field("usuario_pagador_id", UUID.class), p.usuarioId().orElse(null))
                .set(
                        DSL.field("referencia_proveedor", String.class),
                        p.referencia().orElse(null))
                .set(
                        DSL.field("monto", BigDecimal.class),
                        p.monto().map(Dinero::monto).orElse(null))
                .set(
                        DSL.field("moneda", String.class),
                        p.monto().map(m -> m.moneda().name()).orElse(null))
                .set(DSL.field("motivo", String.class), p.motivo().name())
                .set(DSL.field("estado", String.class), PENDIENTE)
                .set(DSL.field("recibido_en", OffsetDateTime.class), p.recibidoEn())
                .execute();
    }

    public Optional<PagoSinAplicar> ver(DSLContext dsl, UUID id) {
        return dsl.selectFrom(TABLA)
                .where(DSL.field("id", UUID.class).eq(id))
                .fetchOptional(PagoSinAplicarRepositorio::leer);
    }

    /** Con candado: dos personas, o una persona y el trabajo, no lo resuelven a la vez. */
    public Optional<PagoSinAplicar> bloquear(DSLContext dsl, UUID id) {
        return dsl.selectFrom(TABLA)
                .where(DSL.field("id", UUID.class).eq(id))
                .forUpdate()
                .fetchOptional(PagoSinAplicarRepositorio::leer);
    }

    /** Los que esperan que termine otro pago de la misma cuota y nadie tomo a mano. Los mas viejos primero. */
    public List<UUID> enEspera(DSLContext dsl, int limite) {
        return dsl.fetch(
                        """
                        SELECT p.id FROM aportes.pago_sin_aplicar p
                         WHERE p.estado = 'PENDIENTE' AND p.motivo = 'PAGO_EN_PROCESO'
                           AND NOT EXISTS (SELECT 1 FROM aportes.resolucion_pago_sin_aplicar r
                                            WHERE r.pago_sin_aplicar_id = p.id AND r.estado = 'PENDIENTE')
                         ORDER BY p.recibido_en, p.id LIMIT ?""",
                        limite)
                .getValues(0, UUID.class);
    }

    /** {@code false} si ya no estaba PENDIENTE: la precondicion va en la escritura. */
    public boolean cerrar(DSLContext dsl, UUID id, String estado, UUID pagoId, OffsetDateTime ahora) {
        return dsl.update(TABLA)
                        .set(DSL.field("estado", String.class), estado)
                        .set(DSL.field("pago_id", UUID.class), pagoId)
                        .set(DSL.field("resuelto_en", OffsetDateTime.class), ahora)
                        .where(DSL.field("id", UUID.class).eq(id))
                        .and(DSL.field("estado", String.class).eq(PENDIENTE))
                        .execute()
                == 1;
    }

    /** Del mas nuevo al mas viejo, con desempate por identificador. {@code despuesDe}: el ultimo de la pagina anterior. */
    public List<PagoSinAplicar> listar(DSLContext dsl, String estado, Optional<UUID> despuesDe, int limite) {
        Condition donde = DSL.field("estado", String.class).eq(estado);
        if (despuesDe.isPresent()) {
            donde = donde.and(
                    "(recibido_en, id) < (SELECT u.recibido_en, u.id FROM aportes.pago_sin_aplicar u WHERE u.id = ?)",
                    despuesDe.get());
        }
        return dsl.selectFrom(TABLA)
                .where(donde)
                .orderBy(DSL.field("recibido_en").desc(), DSL.field("id").desc())
                .limit(limite)
                .fetch(PagoSinAplicarRepositorio::leer);
    }

    private static PagoSinAplicar leer(Record f) {
        BigDecimal monto = f.get("monto", BigDecimal.class);
        return new PagoSinAplicar(
                f.get("id", UUID.class),
                f.get("proveedor_id", UUID.class),
                Optional.ofNullable(f.get("orden_cobro_id", UUID.class)),
                Optional.ofNullable(f.get("obligacion_id", UUID.class)),
                Optional.ofNullable(f.get("usuario_pagador_id", UUID.class)),
                Optional.ofNullable(f.get("referencia_proveedor", String.class)),
                monto == null
                        ? Optional.empty()
                        : Optional.of(Dinero.de(monto, Moneda.valueOf(f.get("moneda", String.class)))),
                MotivoSinAplicar.valueOf(f.get("motivo", String.class)),
                f.get("estado", String.class),
                f.get("recibido_en", OffsetDateTime.class),
                Optional.ofNullable(f.get("resuelto_en", OffsetDateTime.class)));
    }
}
