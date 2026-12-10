package bo.aportaya.transparencia.infraestructura;

import java.time.OffsetDateTime;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/** {@code logro_de_grupo}: append-only. La unicidad la decide el indice {@code UNIQUE} de la clave, no un SELECT previo. */
@Component
public class LogroDeGrupoRepositorio {

    /** @return el id si se otorgo ahora; vacio si esa clave ya estaba (el reintento no escribe nada). */
    public java.util.Optional<UUID> otorgar(
            DSLContext dsl, UUID grupoId, int ciclo, String codigo, String clave, OffsetDateTime ahora) {
        UUID id = UUID.randomUUID();
        int filas = dsl.insertInto(DSL.table(DSL.name("transparencia", "logro_de_grupo")))
                .set(DSL.field("id", UUID.class), id)
                .set(DSL.field("grupo_id", UUID.class), grupoId)
                .set(DSL.field("ciclo", Short.class), (short) ciclo)
                .set(DSL.field("codigo", String.class), codigo)
                .set(DSL.field("clave_idempotencia", String.class), clave)
                .set(DSL.field("otorgado_en", OffsetDateTime.class), ahora)
                .onConflict(DSL.field("clave_idempotencia"))
                .doNothing()
                .execute();
        return filas == 1 ? java.util.Optional.of(id) : java.util.Optional.empty();
    }
}
