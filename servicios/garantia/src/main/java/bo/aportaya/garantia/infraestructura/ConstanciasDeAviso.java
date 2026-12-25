package bo.aportaya.garantia.infraestructura;

import bo.aportaya.garantia.dominio.AvisoGuardado.Tipo;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Table;
import org.jooq.impl.DSL;

/**
 * {@code constancia_aviso_expediente} (R-GAR-21): desde cuando corre cada plazo del expediente. Solo altas; la primera
 * de cada tipo fija la fecha y una repetida no la mueve (unico en la base).
 */
public class ConstanciasDeAviso {

    private static final Table<?> TABLA = DSL.table(DSL.name("garantia", "constancia_aviso_expediente"));

    /** {@code false} si ya habia una de ese tipo. */
    public boolean registrar(
            DSLContext dsl,
            UUID expedienteId,
            Tipo tipo,
            OffsetDateTime guardadoEn,
            OffsetDateTime limite,
            UUID eventoId,
            OffsetDateTime ahora) {
        return dsl.insertInto(TABLA)
                        .set(DSL.field("registro_id", UUID.class), expedienteId)
                        .set(DSL.field("tipo", String.class), tipo.name())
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
        return dsl.select(DSL.field("limite", OffsetDateTime.class))
                .from(TABLA)
                .where(DSL.field("registro_id", UUID.class).eq(expedienteId))
                .and(DSL.field("tipo", String.class).eq(tipo.name()))
                .fetchOptional(f -> f.get(0, OffsetDateTime.class));
    }
}
