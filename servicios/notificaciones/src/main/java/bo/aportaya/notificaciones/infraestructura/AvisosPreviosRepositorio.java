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

    /** Si se dejo esa marca en {@code evento_consumido}, sin mirar si hubo un aviso. */
    public boolean anotado(DSLContext dsl, UUID id, String marca) {
        return dsl.fetchExists(DSL.selectOne()
                .from(DSL.table(DSL.name("notificaciones", "evento_consumido")))
                .where(DSL.field("id_evento", UUID.class).eq(id))
                .and(DSL.field("consumidor", String.class).eq(marca)));
    }
}
