package bo.aportaya.cumplimiento.infraestructura;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/** Lo que el ingreso propio de un reclamo (H3.S7.M1) necesita leer de {@code reclamo_cliente}. */
@Component
public class ReclamoPropioRepositorio {

    /**
     * El reclamo abierto de la misma persona con la misma categoria, producto y texto. Es la
     * idempotencia natural del ingreso desde la app: reintentar el envio no abre otro expediente.
     */
    public Optional<Abierto> abiertoIgual(
            DSLContext dsl, UUID usuarioId, String categoria, String producto, String descripcion) {
        return dsl.select(
                        DSL.field("id", UUID.class),
                        DSL.field("codigo", String.class),
                        DSL.field("plazo_respuesta", OffsetDateTime.class),
                        DSL.field("dias_habiles_plazo", Integer.class),
                        DSL.field("estado", String.class))
                .from(DSL.table(DSL.name("cumplimiento", "reclamo_cliente")))
                .where(DSL.field("usuario_id", UUID.class).eq(usuarioId))
                .and(DSL.field("categoria", String.class).eq(categoria))
                .and(DSL.field("producto", String.class).eq(producto))
                .and(DSL.field("descripcion", String.class).eq(descripcion))
                .and(DSL.field("estado", String.class).in("INGRESADO", "EN_ANALISIS"))
                .orderBy(DSL.field("fecha_ingreso").desc(), DSL.field("id").desc())
                .limit(1)
                .fetchOptional(f -> new Abierto(
                        f.get("id", UUID.class),
                        f.get("codigo", String.class),
                        f.get("plazo_respuesta", OffsetDateTime.class),
                        f.get("dias_habiles_plazo", Integer.class),
                        f.get("estado", String.class)));
    }

    public record Abierto(UUID id, String codigo, OffsetDateTime plazoRespuesta, int diasHabilesPlazo, String estado) {}
}
