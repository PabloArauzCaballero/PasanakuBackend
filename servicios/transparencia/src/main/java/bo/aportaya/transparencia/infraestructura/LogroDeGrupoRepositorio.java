package bo.aportaya.transparencia.infraestructura;

import java.time.OffsetDateTime;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/**
 * {@code logro_de_grupo} (H3.S7.M3): los logros de un grupo, una sola vez por clave de idempotencia. La unicidad la
 * decide el indice {@code uq_logro_de_grupo_clave_idempotencia}, no un {@code SELECT} previo (regla 91.2.4).
 */
@Component
public class LogroDeGrupoRepositorio {

    /** @return true si esta llamada lo otorgo; false si ya estaba otorgado (el reintento no hace nada) */
    public boolean otorgar(
            DSLContext dsl, UUID grupoId, int ciclo, String tipo, String claveDeIdempotencia, OffsetDateTime ahora) {
        return dsl.insertInto(DSL.table(DSL.name("transparencia", "logro_de_grupo")))
                        .set(DSL.field("id", UUID.class), UUID.randomUUID())
                        .set(DSL.field("grupo_id", UUID.class), grupoId)
                        .set(DSL.field("ciclo", Short.class), (short) ciclo)
                        .set(DSL.field("tipo", String.class), tipo)
                        .set(DSL.field("clave_idempotencia", String.class), claveDeIdempotencia)
                        .set(DSL.field("otorgado_en", OffsetDateTime.class), ahora)
                        .onConflict(DSL.field("clave_idempotencia"))
                        .doNothing()
                        .execute()
                == 1;
    }

    public int contar(DSLContext dsl, UUID grupoId, String tipo) {
        return dsl.fetchCount(
                DSL.table(DSL.name("transparencia", "logro_de_grupo")),
                DSL.field("grupo_id", UUID.class)
                        .eq(grupoId)
                        .and(DSL.field("tipo", String.class).eq(tipo)));
    }
}
