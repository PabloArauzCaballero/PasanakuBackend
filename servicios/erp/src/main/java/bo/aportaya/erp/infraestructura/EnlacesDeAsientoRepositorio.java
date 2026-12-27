package bo.aportaya.erp.infraestructura;

import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Repository;

/** {@code enlace_asiento_documento}: solo se agrega. */
@Repository
public class EnlacesDeAsientoRepositorio {

    /** {@code false} si ese hecho del documento ya tenia enlace: lo decide la clave unica, no una lectura previa. */
    public boolean enlazar(DSLContext dsl, String origenTipo, UUID origenId, String hecho, UUID asientoId) {
        return dsl.insertInto(DSL.table(DSL.name("erp", "enlace_asiento_documento")))
                        .columns(
                                DSL.field("origen_tipo"),
                                DSL.field("origen_id"),
                                DSL.field("hecho"),
                                DSL.field("asiento_contable_id"),
                                DSL.field("enlazado_en"))
                        .values(
                                DSL.val(origenTipo),
                                DSL.val(origenId),
                                DSL.val(hecho),
                                DSL.val(asientoId),
                                DSL.field("now()"))
                        .onConflict(DSL.field("origen_tipo"), DSL.field("origen_id"), DSL.field("hecho"))
                        .doNothing()
                        .execute()
                == 1;
    }

    public Optional<UUID> asientoDe(DSLContext dsl, String origenTipo, UUID origenId, String hecho) {
        return dsl.select(DSL.field("asiento_contable_id", UUID.class))
                .from(DSL.table(DSL.name("erp", "enlace_asiento_documento")))
                .where(DSL.field("origen_tipo", String.class)
                        .eq(origenTipo)
                        .and(DSL.field("origen_id", UUID.class).eq(origenId))
                        .and(DSL.field("hecho", String.class).eq(hecho)))
                .fetchOptional(f -> f.get("asiento_contable_id", UUID.class));
    }
}
