package bo.aportaya.notificaciones.infraestructura;

import java.util.List;
import java.util.Optional;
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

    /** El codigo de expediente que leyo la persona en el aviso de ese hecho que quedo en su bandeja; vacio si no hay. */
    public Optional<String> codigoAvisado(DSLContext dsl, UUID usuarioId, String prefijo) {
        return dsl.fetchOptional(
                        """
                        SELECT n.contexto->'variables'->>'codigo' FROM notificaciones.bandeja_entrada b
                          JOIN notificaciones.notificacion n ON n.id = b.notificacion_id
                         WHERE b.usuario_id = ? AND starts_with(n.clave_deduplicacion, ?)
                         ORDER BY n.creada_en DESC LIMIT 1
                        """,
                        usuarioId,
                        prefijo)
                .map(f -> f.get(0, String.class));
    }
}
