package bo.aportaya.nucleofinanciero.infraestructura;

import bo.aportaya.plataforma.datos.Datos;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Table;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Repository;

/**
 * El reclamo de entrega sobre la retencion de una compra (R-BIL-40). Toda precondicion va en el {@code UPDATE}: el
 * vencimiento, la entrega con codigo y la decision de soporte compiten por la misma fila y gana uno solo.
 */
@Repository
public class ReclamoDeRetencionRepositorio {

    private static final Table<?> RETENCION = DSL.table(DSL.name("nucleo_financiero", "retencion_saldo"));

    public record Reclamo(Optional<UUID> reclamoId, String estado, Optional<OffsetDateTime> resueltoEn) {}

    public Reclamo ver(DSLContext dsl, UUID retencionId) {
        return dsl.select(
                        DSL.field("reclamo_id", UUID.class),
                        DSL.field("estado", String.class),
                        DSL.field("reclamo_resuelto_en", OffsetDateTime.class))
                .from(RETENCION)
                .where(DSL.field("id", UUID.class).eq(retencionId))
                .fetchSingle(
                        f -> new Reclamo(Optional.ofNullable(f.value1()), f.value2(), Optional.ofNullable(f.value3())));
    }

    public boolean abierto(DSLContext dsl, UUID retencionId) {
        Reclamo r = ver(dsl, retencionId);
        return r.reclamoId().isPresent() && r.resueltoEn().isEmpty();
    }

    /** ¿Ese reclamo ya congelo otra retencion? Uno solo por compra. */
    public boolean usadoEnOtra(DSLContext dsl, UUID reclamoId, UUID retencionId) {
        return dsl.fetchExists(
                RETENCION,
                DSL.field("reclamo_id", UUID.class).eq(reclamoId),
                DSL.field("id", UUID.class).ne(retencionId));
    }

    /**
     * Deja la retencion quieta. Solo una VIGENTE, sin vencer y sin la entrega confirmada; repetir el mismo reclamo no cambia
     * nada, aunque el vencimiento original ya haya pasado.
     */
    public boolean congelar(DSLContext dsl, UUID retencionId, UUID reclamoId, OffsetDateTime ahora) {
        var reclamo = DSL.field("reclamo_id", UUID.class);
        return Datos.comoSistema(dsl, () -> dsl.update(RETENCION)
                        .set(reclamo, reclamoId)
                        .where(DSL.field("id", UUID.class).eq(retencionId))
                        .and(DSL.field("estado").eq("VIGENTE"))
                        .and(DSL.field("motivo").eq(RetencionRepositorio.MOTIVO_DE_FLUJO_DUENO))
                        .and(reclamo.eq(reclamoId)
                                .or(reclamo.isNull()
                                        .and(DSL.field("ejecucion_pendiente", Boolean.class)
                                                .isFalse())
                                        .and(DSL.field("expira_en", OffsetDateTime.class)
                                                .gt(ahora))))
                        .execute())
                > 0;
    }

    /** A favor del cliente: la plata vuelve a su disponible y el reclamo queda resuelto, en una sola escritura. */
    public boolean liberarAlCliente(
            DSLContext dsl, UUID retencionId, UUID reclamoId, Optional<UUID> liberadaPor, OffsetDateTime ahora) {
        return Datos.comoSistema(dsl, () -> dsl.update(RETENCION)
                        .set(DSL.field("estado", String.class), "LIBERADA")
                        .set(DSL.field("liberada_por", UUID.class), liberadaPor.orElse(null))
                        .set(DSL.field("liberada_en", OffsetDateTime.class), ahora)
                        .set(DSL.field("reclamo_resuelto_en", OffsetDateTime.class), ahora)
                        .where(DSL.field("id", UUID.class).eq(retencionId))
                        .and(DSL.field("estado").eq("VIGENTE"))
                        .and(DSL.field("reclamo_id", UUID.class).eq(reclamoId))
                        .and(DSL.field("ejecucion_pendiente", Boolean.class).isFalse())
                        .execute())
                > 0;
    }
}
