package bo.aportaya.notificaciones.infraestructura;

import java.util.List;
import java.util.UUID;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Repository;

/** Que ya se aviso de un hecho, por la clave {@code <TIPO>:<agregado>:...} de sus notificaciones. */
@Repository
public class AvisosPreviosRepositorio {

    public boolean hayAlguno(DSLContext dsl, UUID agregado, List<String> tipos) {
        Condition alguno = tipos.stream()
                .map(tipo -> DSL.field("clave_deduplicacion", String.class).startsWith(tipo + ":" + agregado + ":"))
                .reduce(DSL.noCondition(), Condition::or);
        return dsl.fetchExists(DSL.selectOne()
                .from(DSL.table(DSL.name("notificaciones", "notificacion")))
                .where(alguno));
    }
}
