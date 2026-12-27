package bo.aportaya.tarifas.infraestructura;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.JSONB;
import org.jooq.impl.DSL;

/** {@code tarifas.simulacion_tarifa}: la corrida que se mira antes de publicar un tarifario. */
final class GuardarSimulacionDeTarifa {

    UUID guardar(
            DSLContext dsl,
            UUID tarifarioId,
            UUID ejecutadaPor,
            String escenario,
            String resultado,
            BigDecimal deltaIngreso,
            int usuariosImpactados,
            OffsetDateTime ahora) {

        UUID id = UUID.randomUUID();
        dsl.insertInto(DSL.table(DSL.name("tarifas", "simulacion_tarifa")))
                .set(DSL.field("id", UUID.class), id)
                .set(DSL.field("tarifario_id", UUID.class), tarifarioId)
                .set(DSL.field("ejecutada_por", UUID.class), ejecutadaPor)
                .set(DSL.field("escenario", JSONB.class), JSONB.valueOf(escenario))
                .set(DSL.field("resultado", JSONB.class), JSONB.valueOf(resultado))
                .set(DSL.field("delta_ingreso_estimado", BigDecimal.class), deltaIngreso)
                .set(DSL.field("usuarios_impactados", Integer.class), usuariosImpactados)
                .set(DSL.field("ejecutada_en", OffsetDateTime.class), ahora)
                .execute();
        return id;
    }
}
