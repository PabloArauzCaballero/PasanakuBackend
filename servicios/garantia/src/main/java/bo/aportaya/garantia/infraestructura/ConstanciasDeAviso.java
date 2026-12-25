package bo.aportaya.garantia.infraestructura;

import bo.aportaya.garantia.dominio.AvisoGuardado.Tipo;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Table;
import org.jooq.impl.DSL;

/**
 * {@code constancia_aviso_expediente} (R-GAR-21): desde cuando corre cada plazo del expediente. Solo altas, una por tipo y
 * origen: repetirla no mueve su fecha (unico en la base). Con las dos vale el limite mas tardio, porque el aviso pudo
 * decirle a la persona una fecha posterior a la que vio al abrir su caso.
 */
public class ConstanciasDeAviso {

    private static final Table<?> TABLA = DSL.table(DSL.name("garantia", "constancia_aviso_expediente"));

    /** Como se entero la persona. */
    public enum Origen {
        AVISO,
        APP
    }

    /** {@code false} si ya habia una de ese tipo y origen. */
    public boolean registrar(
            DSLContext dsl,
            UUID expedienteId,
            Tipo tipo,
            Origen origen,
            OffsetDateTime guardadoEn,
            OffsetDateTime limite,
            UUID eventoId,
            OffsetDateTime ahora) {
        return dsl.insertInto(TABLA)
                        .set(DSL.field("registro_id", UUID.class), expedienteId)
                        .set(DSL.field("tipo", String.class), tipo.name())
                        .set(DSL.field("origen", String.class), origen.name())
                        .set(DSL.field("guardado_en", OffsetDateTime.class), guardadoEn)
                        .set(DSL.field("limite", OffsetDateTime.class), limite)
                        .set(DSL.field("evento_id", UUID.class), eventoId)
                        .set(DSL.field("registrada_en", OffsetDateTime.class), ahora)
                        .onConflictDoNothing()
                        .execute()
                == 1;
    }

    /** Hasta cuando puede responder. Vacio: no consta el aviso, asi que el plazo todavia no corre. */
    public Optional<OffsetDateTime> limite(DSLContext dsl, UUID expedienteId, Tipo tipo) {
        return dsl.select(DSL.max(DSL.field("limite", OffsetDateTime.class)))
                .from(TABLA)
                .where(DSL.field("registro_id", UUID.class).eq(expedienteId))
                .and(DSL.field("tipo", String.class).eq(tipo.name()))
                .fetchOptional(0, OffsetDateTime.class);
    }
}
