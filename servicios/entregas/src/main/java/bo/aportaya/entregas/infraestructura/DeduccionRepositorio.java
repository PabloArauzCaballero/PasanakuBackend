package bo.aportaya.entregas.infraestructura;

import bo.aportaya.plataforma.dominio.Dinero;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/**
 * {@code entregas.deduccion_entrega}: cada descuento aplicado a la bolsa, con su origen. Solo se agrega: los totales de
 * la cabecera los recalcula {@code tg_deduccion_recalcula}, nunca se escriben a mano.
 */
@Component
public class DeduccionRepositorio {

    /** D23 · el tipo de la deuda propia cubierta por el fondo que vuelve al fondo (catalogo cerrado de la base). */
    public static final String REPOSICION_FONDO = "REPOSICION_FONDO_GARANTIA";

    /**
     * La deduccion por una deuda cubierta. La clave es la cobertura: una cobertura, una deduccion por entrega
     * ({@code uq_deduccion_entrega_clave}); si ya estaba, no escribe y devuelve {@code false}.
     */
    public boolean agregar(DSLContext dsl, UUID entregaId, UUID coberturaId, Dinero monto, OffsetDateTime ahora) {
        return dsl.insertInto(DSL.table(DSL.name("entregas", "deduccion_entrega")))
                        .set(DSL.field("entrega_id", UUID.class), entregaId)
                        .set(DSL.field("tipo", String.class), REPOSICION_FONDO)
                        .set(DSL.field("descripcion", String.class), "Deuda propia cubierta por el fondo de garantia")
                        .set(DSL.field("monto", BigDecimal.class), monto.monto())
                        .set(DSL.field("referencia_origen_id", UUID.class), coberturaId)
                        .set(DSL.field("es_obligatoria", Boolean.class), true)
                        .set(DSL.field("aplicada_en", OffsetDateTime.class), ahora)
                        .set(DSL.field("clave_idempotencia", String.class), "deuda-cubierta:" + coberturaId)
                        .onConflictDoNothing()
                        .execute()
                > 0;
    }
}
