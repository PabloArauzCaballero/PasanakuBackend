package bo.aportaya.erp.infraestructura;

import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/** {@code tercero_comercial}: a quien se le compra o se le cobra. Un documento es un solo tercero (R-CTB-04). */
@Component
public class TercerosRepositorio {

    public UUID altaDeTercero(
            DSLContext dsl,
            String tipo,
            String razonSocial,
            String numeroDocumento,
            String email,
            UUID cuentaContableId,
            UUID creadoPor) {

        UUID id = UUID.randomUUID();
        dsl.insertInto(DSL.table(DSL.name("erp", "tercero_comercial")))
                .set(DSL.field("id", UUID.class), id)
                .set(DSL.field("tipo", String.class), tipo)
                .set(DSL.field("razon_social", String.class), razonSocial)
                .set(DSL.field("numero_documento", String.class), numeroDocumento)
                .set(DSL.field("email", String.class), email)
                .set(DSL.field("cuenta_contable_id", UUID.class), cuentaContableId)
                .set(DSL.field("creado_por", UUID.class), creadoPor)
                .set(DSL.field("estado", String.class), "ACTIVO")
                .execute();
        return id;
    }

    /**
     * El tercero de ese documento, escrito como se escriba (R-CTB-04). Toma el candado del documento: de dos altas a la vez,
     * la segunda ve la primera. Si de antes hay dos parecidos, gana el escrito igual.
     */
    public Optional<Tercero> terceroPorDocumento(DSLContext dsl, String numeroDocumento) {
        dsl.execute(
                "SELECT pg_advisory_xact_lock(hashtextextended('tercero_documento|' || erp.fn_ctb_normalizar(?), 0::bigint))",
                numeroDocumento);
        return dsl.select(
                        DSL.field("id", UUID.class),
                        DSL.field("tipo", String.class),
                        DSL.field("estado", String.class),
                        DSL.field("razon_social", String.class))
                .from(DSL.table(DSL.name("erp", "tercero_comercial")))
                .where(DSL.condition(
                        "erp.fn_ctb_normalizar(numero_documento) = erp.fn_ctb_normalizar(?)", numeroDocumento))
                .orderBy(
                        DSL.field("numero_documento = ?", Boolean.class, numeroDocumento)
                                .desc(),
                        DSL.field("id"))
                .limit(1)
                .fetchOptional(f -> new Tercero(
                        f.get("id", UUID.class),
                        f.get("tipo", String.class),
                        f.get("estado", String.class),
                        f.get("razon_social", String.class)));
    }

    public Optional<Tercero> terceroPorId(DSLContext dsl, UUID id) {
        return dsl.select(
                        DSL.field("id", UUID.class),
                        DSL.field("tipo", String.class),
                        DSL.field("estado", String.class),
                        DSL.field("razon_social", String.class))
                .from(DSL.table(DSL.name("erp", "tercero_comercial")))
                .where(DSL.field("id", UUID.class).eq(id))
                .fetchOptional(f -> new Tercero(
                        f.get("id", UUID.class),
                        f.get("tipo", String.class),
                        f.get("estado", String.class),
                        f.get("razon_social", String.class)));
    }

    public record Tercero(UUID id, String tipo, String estado, String razonSocial) {}
}
