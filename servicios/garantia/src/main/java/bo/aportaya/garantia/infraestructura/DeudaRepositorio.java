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

    /** Una deuda viva: se debe todavia. La unica definicion; PAGADA, CONDONADA y CASTIGADA no lo son. */
    public static final java.util.List<String> VIVAS =
            java.util.List.of("VIGENTE", "EN_MORA", "EN_PLAN_DE_PAGO", "JUDICIALIZADA");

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
                        DSL.field("capital_original", BigDecimal.class),
                        DSL.field("total_abonado", BigDecimal.class),
                        DSL.field("moneda", String.class),
                        DSL.field("version", Integer.class))
                .from(DSL.table(DSL.name("garantia", "deuda_participante")))
                .where(DSL.field("participante_id", UUID.class).eq(participanteId))
                .and(DSL.field("acreedor", String.class).eq("FONDO_GARANTIA"))
                .and(DSL.field("saldo_actual", BigDecimal.class).gt(BigDecimal.ZERO))
                .and(DSL.field("estado", String.class).in("VIGENTE", "EN_MORA", "EN_PLAN_DE_PAGO"))
                .orderBy(DSL.field("fecha_exigibilidad"), DSL.field("id"))
                .forUpdate()
                .fetch(this::aDeudaConElFondo);
    }

    /** Las deudas vivas del participante con el fondo, sin candado (lectura). */
    public java.util.List<DeudaConElFondo> deLosParticipantes(DSLContext dsl, UUID participanteId) {
        return dsl.select(
                        DSL.field("id", UUID.class),
                        DSL.field("grupo_id", UUID.class),
                        DSL.field("saldo_actual", BigDecimal.class),
                        DSL.field("capital_original", BigDecimal.class),
                        DSL.field("total_abonado", BigDecimal.class),
                        DSL.field("moneda", String.class),
                        DSL.field("version", Integer.class))
                .from(DSL.table(DSL.name("garantia", "deuda_participante")))
                .where(DSL.field("participante_id", UUID.class).eq(participanteId))
                .and(DSL.field("acreedor", String.class).eq("FONDO_GARANTIA"))
                .and(DSL.field("saldo_actual", BigDecimal.class).gt(BigDecimal.ZERO))
                .and(DSL.field("estado", String.class).in("VIGENTE", "EN_MORA", "EN_PLAN_DE_PAGO"))
                .fetch(this::aDeudaConElFondo);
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
            Dinero aplicadoACapital,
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
                .set(DSL.field("aplicado_a_capital", BigDecimal.class), aplicadoACapital.monto())
                .set(
                        DSL.field("aplicado_a_recargos", BigDecimal.class),
                        monto.menos(aplicadoACapital).monto())
                .set(DSL.field("saldo_resultante", BigDecimal.class), saldoResultante.monto())
                .set(DSL.field("fecha", java.time.OffsetDateTime.class), ahora)
                .set(claveCampo, clave)
                .onConflict(DSL.field("deuda_id", UUID.class), claveCampo)
                .where(claveCampo.isNotNull())
                .doNothing()
                .returningResult(DSL.field("id", UUID.class))
                .fetchOptional(r -> r.value1());
    }

    public record DeudaConRecargo(
            UUID id, UUID registroId, UUID grupoId, Dinero capital, Dinero recargos, Dinero saldo, int version) {}

    /** F3.S3.M4 · la deuda del expediente, con candado, con lo que lleva de recargo. */
    public Optional<DeudaConRecargo> bloquearDelExpediente(DSLContext dsl, UUID registroId) {
        return dsl.select(
                        DSL.field("id", UUID.class),
                        DSL.field("grupo_id", UUID.class),
                        DSL.field("capital_original", BigDecimal.class),
                        DSL.field("recargos_acumulados", BigDecimal.class),
                        DSL.field("saldo_actual", BigDecimal.class),
                        DSL.field("moneda", String.class),
                        DSL.field("version", Integer.class))
                .from(DSL.table(DSL.name("garantia", "deuda_participante")))
                .where(DSL.field("registro_id", UUID.class).eq(registroId))
                .forUpdate()
                .fetchOptional(f -> {
                    Moneda m = Moneda.valueOf(f.get("moneda", String.class));
                    return new DeudaConRecargo(
                            f.get("id", UUID.class),
                            registroId,
                            f.get("grupo_id", UUID.class),
                            Dinero.de(f.get("capital_original", BigDecimal.class), m),
                            Dinero.de(f.get("recargos_acumulados", BigDecimal.class), m),
                            Dinero.de(f.get("saldo_actual", BigDecimal.class), m),
                            f.get("version", Integer.class));
                });
    }

    /**
     * Suma el recargo A LA DEUDA, una sola vez: la precondicion ({@code recargos_acumulados = 0}) va en el UPDATE, no en
     * un {@code if} previo (regla 96.3.2). {@code false} = ya tenia recargo.
     */
    public boolean sumarRecargo(DSLContext dsl, UUID deudaId, Dinero recargo, int versionLeida) {
        var recargos = DSL.field("recargos_acumulados", BigDecimal.class);
        var saldo = DSL.field("saldo_actual", BigDecimal.class);
        return dsl.update(DSL.table(DSL.name("garantia", "deuda_participante")))
                        .set(recargos, recargo.monto())
                        .set(saldo, saldo.plus(recargo.monto()))
                        .set(DSL.field("version", Integer.class), versionLeida + 1)
                        .where(DSL.field("id", UUID.class).eq(deudaId))
                        .and(recargos.eq(BigDecimal.ZERO))
                        .and(DSL.field("version", Integer.class).eq(versionLeida))
                        .execute()
                == 1;
    }

    /** Quita el recargo (contra-asiento aparte); solo si el saldo aun lo contiene. {@code false} = ya no se puede. */
    public boolean quitarRecargo(DSLContext dsl, UUID deudaId, Dinero recargo, int versionLeida) {
        var recargos = DSL.field("recargos_acumulados", BigDecimal.class);
        var saldo = DSL.field("saldo_actual", BigDecimal.class);
        return dsl.update(DSL.table(DSL.name("garantia", "deuda_participante")))
                        .set(recargos, BigDecimal.ZERO)
                        .set(saldo, saldo.minus(recargo.monto()))
                        .set(DSL.field("version", Integer.class), versionLeida + 1)
                        .where(DSL.field("id", UUID.class).eq(deudaId))
                        .and(recargos.eq(recargo.monto()))
                        .and(saldo.ge(recargo.monto()))
                        // Si ya se pago parte del recargo (se abono mas que el capital), no se anula: se reembolsa.
                        .and(DSL.field("total_abonado", BigDecimal.class)
                                .le(DSL.field("capital_original", BigDecimal.class)))
                        .and(DSL.field("version", Integer.class).eq(versionLeida))
                        .execute()
                == 1;
    }

    /** Un descargo ACEPTADO del expediente: lo que habilita anular el recargo. */
    public boolean hayDescargoAceptado(DSLContext dsl, UUID registroId, UUID descargoId) {
        return dsl.fetchExists(DSL.selectOne()
                .from(DSL.table(DSL.name("garantia", "descargo_participante")))
                .where(DSL.field("id", UUID.class).eq(descargoId))
                .and(DSL.field("registro_id", UUID.class).eq(registroId))
                .and(DSL.field("estado", String.class).eq("ACEPTADO")));
    }

    private DeudaConElFondo aDeudaConElFondo(org.jooq.Record f) {
        Moneda m = Moneda.valueOf(f.get("moneda", String.class));
        BigDecimal pendiente = f.get("capital_original", BigDecimal.class)
                .subtract(f.get("total_abonado", BigDecimal.class))
                .max(BigDecimal.ZERO);
        return new DeudaConElFondo(
                f.get("id", UUID.class),
                f.get("grupo_id", UUID.class),
                Dinero.de(f.get("saldo_actual", BigDecimal.class), m),
                Dinero.de(pendiente, m),
                f.get("version", Integer.class));
    }

    /**
     * {@code saldo}: lo que debe en total (capital + recargo). {@code capitalPendiente}: lo que le debe AL FONDO; el
     * recargo es del perjudicado, no del fondo, y no se le acredita a este.
     */
    public record DeudaConElFondo(UUID id, UUID grupoId, Dinero saldo, Dinero capitalPendiente, int version) {}

    /** F3.S3.M6 · lo que el fondo del grupo no va a recuperar: el capital pendiente de las deudas vivas, con candado. */
    public Dinero incobrableDelGrupo(DSLContext dsl, UUID grupoId, Moneda moneda) {
        return dsl
                .select(
                        DSL.field("id", UUID.class),
                        DSL.field("grupo_id", UUID.class),
                        DSL.field("saldo_actual", BigDecimal.class),
                        DSL.field("capital_original", BigDecimal.class),
                        DSL.field("total_abonado", BigDecimal.class),
                        DSL.field("moneda", String.class),
                        DSL.field("version", Integer.class))
                .from(DSL.table(DSL.name("garantia", "deuda_participante")))
                .where(DSL.field("grupo_id", UUID.class).eq(grupoId))
                .and(DSL.field("acreedor", String.class).eq("FONDO_GARANTIA"))
                .and(DSL.field("moneda", String.class).eq(moneda.name()))
                .and(DSL.field("estado", String.class).in(VIVAS))
                .forUpdate()
                .fetch(this::aDeudaConElFondo)
                .stream()
                .map(DeudaConElFondo::capitalPendiente)
                .reduce(Dinero.cero(moneda), Dinero::mas);
    }

    /** H3.S7.M3 · cuantas deudas vivas con el fondo tiene el grupo (lectura, sin candado): devolver con deudas vivas es repartir plata con dueno. */
    public int contarVivasDelGrupo(DSLContext dsl, UUID grupoId) {
        return dsl.fetchCount(
                DSL.table(DSL.name("garantia", "deuda_participante")),
                DSL.field("grupo_id", UUID.class)
                        .eq(grupoId)
                        .and(DSL.field("acreedor", String.class).eq("FONDO_GARANTIA"))
                        .and(DSL.field("estado", String.class).in(VIVAS)));
    }

    /** Castigar no borra la deuda: queda con su saldo, en estado CASTIGADA. */
    public int castigarLasDelGrupo(DSLContext dsl, UUID grupoId) {
        return dsl.update(DSL.table(DSL.name("garantia", "deuda_participante")))
                .set(DSL.field("estado", String.class), "CASTIGADA")
                .set(
                        DSL.field("version", Integer.class),
                        DSL.field("version", Integer.class).plus(1))
                .where(DSL.field("grupo_id", UUID.class).eq(grupoId))
                .and(DSL.field("acreedor", String.class).eq("FONDO_GARANTIA"))
                .and(DSL.field("estado", String.class).in(VIVAS))
                .execute();
    }

    public record Deuda(UUID id, UUID usuarioId, Dinero saldoActual, String estado, boolean esSubrogada, int version) {}
}
