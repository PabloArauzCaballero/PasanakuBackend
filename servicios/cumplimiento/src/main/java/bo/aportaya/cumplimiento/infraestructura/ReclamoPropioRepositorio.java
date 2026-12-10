package bo.aportaya.cumplimiento.infraestructura;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/** La lectura de {@code reclamo_cliente} que hace falta para que el reclamo propio sea idempotente (H3.S7.M1). */
@Component
public class ReclamoPropioRepositorio {

    /**
     * Un reclamo propio abierto con el mismo contenido: el reintento del participante no abre otro. `reclamo_cliente` no
     * tiene columna de clave de idempotencia, asi que la identidad es el contenido.
     */
    public Optional<ReclamoAbierto> abiertoIgual(
            DSLContext dsl, UUID usuarioId, String categoria, String producto, String descripcion) {
        return dsl.select(
                        DSL.field("id", UUID.class),
                        DSL.field("codigo", String.class),
                        DSL.field("plazo_respuesta", OffsetDateTime.class),
                        DSL.field("dias_habiles_plazo", Short.class),
                        DSL.field("estado", String.class))
                .from(DSL.table(DSL.name("cumplimiento", "reclamo_cliente")))
                .where(DSL.field("usuario_id", UUID.class).eq(usuarioId))
                .and(DSL.field("categoria", String.class).eq(categoria))
                .and(DSL.field("producto", String.class).eq(producto))
                .and(DSL.field("descripcion", String.class).eq(descripcion))
                .and(DSL.field("estado", String.class).ne("CERRADO"))
                .orderBy(DSL.field("fecha_ingreso"))
                .limit(1)
                .fetchOptional(f -> new ReclamoAbierto(
                        f.get("id", UUID.class),
                        f.get("codigo", String.class),
                        f.get("plazo_respuesta", OffsetDateTime.class),
                        f.get("dias_habiles_plazo", Short.class).intValue(),
                        f.get("estado", String.class)));
    }

    public record ReclamoAbierto(UUID id, String codigo, OffsetDateTime plazo, int diasHabiles, String estado) {}
}
