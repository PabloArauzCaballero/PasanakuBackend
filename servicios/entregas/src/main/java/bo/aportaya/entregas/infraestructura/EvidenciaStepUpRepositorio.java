package bo.aportaya.entregas.infraestructura;

import java.time.OffsetDateTime;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/**
 * {@code entregas.evidencia_step_up_entrega}: el {@code jti} de la evidencia step-up, consumido una sola vez.
 *
 * <p>El {@code INSERT ... ON CONFLICT (jti) DO NOTHING} es la barrera real ({@code uq_evidencia_step_up_entrega_jti}):
 * de dos actos con el mismo {@code jti}, simultaneos o no, solo uno gana la fila. La tabla es append-only
 * ({@code tg_evidencia_step_up_entrega_append_only}, sin UPDATE ni DELETE para {@code svc_entregas}).
 */
@Component
public class EvidenciaStepUpRepositorio {

    /** {@code true} si este acto consumio el {@code jti}; {@code false} si ya estaba usado. */
    public boolean consumir(
            DSLContext dsl,
            UUID jti,
            UUID usuarioId,
            UUID entregaId,
            String acto,
            OffsetDateTime ahora,
            OffsetDateTime venceEn) {
        return dsl.insertInto(DSL.table(DSL.name("entregas", "evidencia_step_up_entrega")))
                        .columns(
                                DSL.field("id"),
                                DSL.field("jti"),
                                DSL.field("usuario_id"),
                                DSL.field("entrega_id"),
                                DSL.field("acto"),
                                DSL.field("consumida_en"),
                                DSL.field("vence_en"))
                        .values(
                                DSL.val(UUID.randomUUID()),
                                DSL.val(jti),
                                DSL.val(usuarioId),
                                DSL.val(entregaId),
                                DSL.val(acto),
                                DSL.val(ahora),
                                DSL.val(venceEn))
                        .onConflict(DSL.field("jti"))
                        .doNothing()
                        .execute()
                == 1;
    }
}
