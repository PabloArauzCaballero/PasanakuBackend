package bo.aportaya.garantia.infraestructura;

import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/**
 * {@code deuda_participante}: lo que queda debiendo quien hizo que el fondo pagara.
 *
 * <p>Vive aparte de {@link FondoRepositorio} porque es otra cosa. El fondo es un saldo
 * colectivo que sube con aportes y baja con coberturas; la deuda es una obligacion
 * personal, con acreedor, exigibilidad y prescripcion. Mezclarlas en un repositorio
 * hacia que cada cambio de una hiciera releer la otra.
 *
 * <p>Los plazos —exigibilidad y prescripcion— se guardan al crear la deuda y no se
 * recalculan al consultarla (invariante 8): una deuda que prescribe segun cuando se la
 * mire no prescribe nunca.
 */
@Component
public class DeudaRepositorio {

    public Optional<Deuda> deudaDe(DSLContext dsl, UUID registroId) {
        return dsl.select(
                        DSL.field("id", UUID.class),
                        DSL.field("usuario_id", UUID.class),
                        DSL.field("saldo_actual", BigDecimal.class),
                        DSL.field("moneda", String.class),
                        DSL.field("estado", String.class),
                        DSL.field("es_subrogada", Boolean.class),
                        DSL.field("version", Integer.class))
                .from(DSL.table(DSL.name("garantia", "deuda_participante")))
                .where(DSL.field("registro_id", UUID.class).eq(registroId))
                .fetchOptional(f -> new Deuda(
                        f.get("id", UUID.class),
                        f.get("usuario_id", UUID.class),
                        Dinero.de(
                                f.get("saldo_actual", BigDecimal.class), Moneda.valueOf(f.get("moneda", String.class))),
                        f.get("estado", String.class),
                        f.get("es_subrogada", Boolean.class),
                        f.get("version", Integer.class)));
    }

    /** F3.S3.M3 · las deudas vivas del participante con el fondo, con candado, la mas antigua primero. */
    public java.util.List<DeudaConElFondo> bloquearLasDelParticipante(DSLContext dsl, UUID participanteId) {
        return dsl.select(
                        DSL.field("id", UUID.class),
                        DSL.field("grupo_id", UUID.class),
                        DSL.field("saldo_actual", BigDecimal.class),
                        DSL.field("moneda", String.class),
                        DSL.field("version", Integer.class))
                .from(DSL.table(DSL.name("garantia", "deuda_participante")))
                .where(DSL.field("participante_id", UUID.class).eq(participanteId))
                .and(DSL.field("acreedor", String.class).eq("FONDO_GARANTIA"))
                .and(DSL.field("saldo_actual", BigDecimal.class).gt(BigDecimal.ZERO))
                .and(DSL.field("estado", String.class).in("VIGENTE", "EN_MORA", "EN_PLAN_DE_PAGO"))
                .orderBy(DSL.field("fecha_exigibilidad"), DSL.field("id"))
                .forUpdate()
                .fetch(f -> new DeudaConElFondo(
                        f.get("id", UUID.class),
                        f.get("grupo_id", UUID.class),
                        Dinero.de(
                                f.get("saldo_actual", BigDecimal.class), Moneda.valueOf(f.get("moneda", String.class))),
                        f.get("version", Integer.class)));
    }

    /** Las deudas vivas del participante con el fondo, sin candado (lectura). */
    public java.util.List<DeudaConElFondo> deLosParticipantes(DSLContext dsl, UUID participanteId) {
        return dsl.select(
                        DSL.field("id", UUID.class),
                        DSL.field("grupo_id", UUID.class),
                        DSL.field("saldo_actual", BigDecimal.class),
                        DSL.field("moneda", String.class),
                        DSL.field("version", Integer.class))
                .from(DSL.table(DSL.name("garantia", "deuda_participante")))
                .where(DSL.field("participante_id", UUID.class).eq(participanteId))
                .and(DSL.field("acreedor", String.class).eq("FONDO_GARANTIA"))
                .and(DSL.field("saldo_actual", BigDecimal.class).gt(BigDecimal.ZERO))
                .and(DSL.field("estado", String.class).in("VIGENTE", "EN_MORA", "EN_PLAN_DE_PAGO"))
                .fetch(f -> new DeudaConElFondo(
                        f.get("id", UUID.class),
                        f.get("grupo_id", UUID.class),
                        Dinero.de(
                                f.get("saldo_actual", BigDecimal.class), Moneda.valueOf(f.get("moneda", String.class))),
                        f.get("version", Integer.class)));
    }

    /** Baja el saldo de la deuda por un abono; PAGADA si queda en cero. Con version: nadie la movio en el medio. */
    public boolean abonar(DSLContext dsl, UUID deudaId, Dinero abono, int versionLeida) {
        var saldo = DSL.field("saldo_actual", BigDecimal.class);
        return dsl.update(DSL.table(DSL.name("garantia", "deuda_participante")))
                        .set(saldo, saldo.minus(abono.monto()))
                        .set(
                                DSL.field("total_abonado", BigDecimal.class),
                                DSL.field("total_abonado", BigDecimal.class).plus(abono.monto()))
                        .set(
                                DSL.field("estado", String.class),
                                DSL.when(saldo.minus(abono.monto()).eq(BigDecimal.ZERO), "PAGADA")
                                        .otherwise(DSL.field("estado", String.class)))
                        .set(DSL.field("version", Integer.class), versionLeida + 1)
                        .where(DSL.field("id", UUID.class)
                                .eq(deudaId)
                                .and(DSL.field("version", Integer.class).eq(versionLeida)))
                        .execute()
                == 1;
    }

    /** El abono, append-only, con la clave del pago que lo origina; vacio si ese pago ya se habia imputado. */
    public java.util.Optional<UUID> registrarAbono(
            DSLContext dsl,
            UUID deudaId,
            UUID pagoId,
            Dinero monto,
            Dinero saldoResultante,
            UUID movimientoFondoId,
            String clave,
            java.time.OffsetDateTime ahora) {
        UUID id = UUID.randomUUID();
        var claveCampo = DSL.field("clave_idempotencia", String.class);
        return dsl.insertInto(DSL.table(DSL.name("garantia", "abono_recuperacion")))
                .set(DSL.field("id", UUID.class), id)
                .set(DSL.field("deuda_id", UUID.class), deudaId)
                .set(DSL.field("pago_id", UUID.class), pagoId)
                .set(DSL.field("movimiento_fondo_id", UUID.class), movimientoFondoId)
                .set(DSL.field("monto", BigDecimal.class), monto.monto())
                .set(DSL.field("origen", String.class), "PAGO_VOLUNTARIO")
                .set(DSL.field("aplicado_a_capital", BigDecimal.class), monto.monto())
                .set(DSL.field("aplicado_a_recargos", BigDecimal.class), BigDecimal.ZERO)
                .set(DSL.field("saldo_resultante", BigDecimal.class), saldoResultante.monto())
                .set(DSL.field("fecha", java.time.OffsetDateTime.class), ahora)
                .set(claveCampo, clave)
                .onConflict(DSL.field("deuda_id", UUID.class), claveCampo)
                .where(claveCampo.isNotNull())
                .doNothing()
                .returningResult(DSL.field("id", UUID.class))
                .fetchOptional(r -> r.value1());
    }

    public record DeudaConElFondo(UUID id, UUID grupoId, Dinero saldo, int version) {}

    public record Deuda(UUID id, UUID usuarioId, Dinero saldoActual, String estado, boolean esSubrogada, int version) {}
}
