package bo.aportaya.nucleofinanciero.infraestructura;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/** Las ordenes de retiro de PERSONAS que todavia no terminaron, de la mas vieja a la mas nueva. */
@Component
public class ColaDeRetirosRepositorio {

    /**
     * Una tanda despues del cursor. Se recorren todas: con un tope fijo, las que el proveedor tarda en contestar taparian
     * para siempre a las que llegaron despues. El retiro del socio queda afuera: tiene su propia bandera (CU-149).
     */
    public List<Pendiente> pendientes(DSLContext dsl, Optional<Pendiente> despuesDe, int limite) {
        var solicitada = DSL.field("o.solicitada_en", OffsetDateTime.class);
        var id = DSL.field("o.id", UUID.class);
        var condicion = DSL.field("o.estado", String.class)
                .in("AUTORIZADA", "EN_PROCESO")
                .and(DSL.field("c.tipo", String.class).eq("USUARIO"));
        if (despuesDe.isPresent()) {
            condicion = condicion.and(DSL.row(solicitada, id)
                    .gt(DSL.row(
                            DSL.val(despuesDe.get().solicitadaEn()),
                            DSL.val(despuesDe.get().ordenId()))));
        }
        return dsl.select(id, solicitada)
                .from(DSL.table(DSL.name("nucleo_financiero", "orden_retiro")).as("o"))
                .join(DSL.table(DSL.name("nucleo_financiero", "cuenta_billetera"))
                        .as("c"))
                .on(DSL.field("c.id", UUID.class).eq(DSL.field("o.cuenta_billetera_id", UUID.class)))
                .where(condicion)
                .orderBy(solicitada, id)
                .limit(limite)
                .fetch(f -> new Pendiente(f.value1(), f.value2()));
    }

    public record Pendiente(UUID ordenId, OffsetDateTime solicitadaEn) {}
}
