package bo.aportaya.nucleofinanciero.infraestructura;

import java.time.OffsetDateTime;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Repository;

/** Cuantas veces, y cuando, a una persona se le rechazo mandarle a una misma billetera. Nunca el importe ni el porque. */
@Repository
public class RechazoDeRecepcionRepositorio {

    public void anotar(DSLContext dsl, UUID quienEnvia, UUID cuentaDestinoId, OffsetDateTime ahora) {
        dsl.insertInto(DSL.table(DSL.name("nucleo_financiero", "rechazo_de_recepcion")))
                .set(DSL.field("id", UUID.class), UUID.randomUUID())
                .set(DSL.field("usuario_id", UUID.class), quienEnvia)
                .set(DSL.field("cuenta_destino_id", UUID.class), cuentaDestinoId)
                .set(DSL.field("ocurrido_en", OffsetDateTime.class), ahora)
                .execute();
    }

    public int desde(DSLContext dsl, UUID quienEnvia, UUID cuentaDestinoId, OffsetDateTime desde) {
        return dsl.fetchCount(DSL.selectOne()
                .from(DSL.table(DSL.name("nucleo_financiero", "rechazo_de_recepcion")))
                .where(DSL.field("usuario_id", UUID.class).eq(quienEnvia))
                .and(DSL.field("cuenta_destino_id", UUID.class).eq(cuentaDestinoId))
                .and(DSL.field("ocurrido_en", OffsetDateTime.class).gt(desde)));
    }
}
