package bo.aportaya.tarifas.infraestructura;

import java.time.OffsetDateTime;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;

/** Lo que se anota del aviso de un cambio de tarifario (R-TAR-08). Se usa a traves de {@link CambioTarifarioRepositorio}. */
class AnotacionDeAvisoRepositorio {

    /** Anota el aviso: la fecha se GUARDA, y es contra ella que corre el preaviso. */
    public void anotarAviso(DSLContext dsl, UUID cambioId, String canal, int notificados, OffsetDateTime ahora) {
        dsl.update(DSL.table(DSL.name("tarifas", "cambio_tarifario")))
                .set(DSL.field("fecha_aviso", OffsetDateTime.class), ahora)
                .set(DSL.field("canal_aviso", String.class), canal)
                .set(DSL.field("usuarios_notificados", Integer.class), notificados)
                .set(DSL.field("publicado_en", OffsetDateTime.class), ahora)
                .where(DSL.field("id", UUID.class).eq(cambioId))
                .execute();
    }

    /** Publicado y todavia sin avisar: la fecha del aviso la pone {@link #anotarAviso} cuando consta que la gente lo tiene. */
    public void anotarPublicacion(DSLContext dsl, UUID cambioId, String canal, OffsetDateTime ahora) {
        dsl.update(DSL.table(DSL.name("tarifas", "cambio_tarifario")))
                .set(DSL.field("canal_aviso", String.class), canal)
                .set(DSL.field("publicado_en", OffsetDateTime.class), ahora)
                .where(DSL.field("id", UUID.class).eq(cambioId))
                .execute();
    }

    /** {@code false} si ya tenia fecha: un segundo aviso no mueve el preaviso. */
    public boolean anotarAvisoGuardado(DSLContext dsl, UUID cambioId, int notificados, OffsetDateTime guardadoEn) {
        return dsl.update(DSL.table(DSL.name("tarifas", "cambio_tarifario")))
                        .set(DSL.field("fecha_aviso", OffsetDateTime.class), guardadoEn)
                        .set(DSL.field("usuarios_notificados", Integer.class), notificados)
                        .where(DSL.field("id", UUID.class).eq(cambioId))
                        .and(DSL.field("fecha_aviso").isNull())
                        .execute()
                == 1;
    }

    /** Solo para mas tarde: la gente ya leyo una fecha y no puede encontrarse el precio nuevo antes. */
    public void correrVigencia(DSLContext dsl, UUID tarifarioId, OffsetDateTime desde) {
        dsl.update(DSL.table(DSL.name("catalogo", "tarifario")))
                .set(DSL.field("vigente_desde", OffsetDateTime.class), desde)
                .where(DSL.field("id", UUID.class).eq(tarifarioId))
                .and(DSL.field("estado", String.class).eq("EN_PREAVISO"))
                .and(DSL.field("vigente_desde", OffsetDateTime.class).lt(desde))
                .execute();
    }
}
