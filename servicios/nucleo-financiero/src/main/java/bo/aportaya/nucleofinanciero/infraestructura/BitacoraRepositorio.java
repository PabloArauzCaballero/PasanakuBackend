package bo.aportaya.nucleofinanciero.infraestructura;

import java.time.OffsetDateTime;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.JSONB;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/** {@code comun.bitacora_evento}: quien decidio que. La huella y el encadenado los pone la base (R-AUD-02, R-AUD-09). */
@Component
public class BitacoraRepositorio {

    /** @param detalle JSON con identificadores y estados, sin importes ni datos de personas */
    public void cambioDeEstado(
            DSLContext dsl,
            String entidad,
            UUID entidadId,
            UUID actorId,
            String actorRol,
            UUID correlacion,
            String detalle,
            String motivo,
            OffsetDateTime ahora) {
        dsl.insertInto(DSL.table(DSL.name("comun", "bitacora_evento")))
                .set(DSL.field("id", UUID.class), UUID.randomUUID())
                .set(DSL.field("entidad", String.class), entidad)
                .set(DSL.field("entidad_id", UUID.class), entidadId)
                .set(DSL.field("accion", String.class), "CAMBIO_ESTADO")
                .set(DSL.field("actor_usuario_id", UUID.class), actorId)
                .set(DSL.field("actor_rol", String.class), actorRol)
                .set(DSL.field("origen", String.class), "API_PUBLICA")
                .set(DSL.field("correlation_id", UUID.class), correlacion)
                .set(DSL.field("valor_nuevo", JSONB.class), JSONB.valueOf(detalle))
                .set(DSL.field("motivo", String.class), motivo)
                .set(DSL.field("fecha_hora", OffsetDateTime.class), ahora)
                .execute();
    }
}
