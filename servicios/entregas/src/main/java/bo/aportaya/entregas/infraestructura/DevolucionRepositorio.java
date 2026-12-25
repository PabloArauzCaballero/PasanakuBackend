package bo.aportaya.entregas.infraestructura;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/** Los datos de la devolucion en {@code orden_desembolso} (R-DES-10): van con el estado y solo con el. */
@Component
public class DevolucionRepositorio {

    public static final String DEVUELTA = "DEVUELTA_POR_BANCO";

    /** El banco devolvio la plata de la orden. La precondicion va en la escritura: solo desde donde se leyo. */
    public boolean devolver(
            DSLContext dsl, UUID id, String estadoLeido, String referencia, String motivo, OffsetDateTime ahora) {
        return dsl.update(DSL.table(DSL.name("entregas", "orden_desembolso")))
                        .set(DSL.field("estado", String.class), DEVUELTA)
                        .set(DSL.field("devuelta_en", OffsetDateTime.class), ahora)
                        .set(DSL.field("devolucion_ref", String.class), referencia)
                        .set(DSL.field("motivo_devolucion", String.class), motivo)
                        .where(DSL.field("id", UUID.class).eq(id))
                        .and(DSL.field("estado", String.class).eq(estadoLeido))
                        .execute()
                == 1;
    }

    /** La referencia con que el banco devolvio esa orden; vacio si no la devolvio. */
    public Optional<String> referenciaDeDevolucion(DSLContext dsl, UUID id) {
        return dsl.select(DSL.field("devolucion_ref", String.class))
                .from(DSL.table(DSL.name("entregas", "orden_desembolso")))
                .where(DSL.field("id", UUID.class).eq(id))
                .and(DSL.field("devolucion_ref").isNotNull())
                .fetchOptional(DSL.field("devolucion_ref", String.class));
    }

    /** ¿El banco ya devolvio una orden de esa entrega hecha a esa cuenta, por uno de esos motivos? */
    public boolean devueltaDeEsaCuenta(DSLContext dsl, UUID entregaId, UUID cuentaId, Collection<String> motivos) {
        return dsl.fetchExists(DSL.selectOne()
                .from(DSL.table(DSL.name("entregas", "orden_desembolso")))
                .where(DSL.field("entrega_id", UUID.class).eq(entregaId))
                .and(DSL.field("cuenta_destino_id", UUID.class).eq(cuentaId))
                .and(DSL.field("estado", String.class).eq(DEVUELTA))
                .and(DSL.field("motivo_devolucion", String.class).in(motivos)));
    }

    /**
     * Que pago de su entrega es esa orden: 1 el primero, 2 el que sale despues de una devolucion. Los avisos viajan por temas
     * distintos y sin orden entre si; con el numero, quien los recibe distingue un pago nuevo de uno repetido.
     */
    public int numeroDePago(DSLContext dsl, UUID entregaId, UUID ordenId) {
        return 1
                + dsl.fetchCount(
                        DSL.table(DSL.name("entregas", "orden_desembolso")),
                        DSL.field("entrega_id", UUID.class).eq(entregaId),
                        DSL.field("id", UUID.class).ne(ordenId),
                        DSL.field("estado", String.class).eq(DEVUELTA),
                        DSL.field("acreditada_en").isNotNull());
    }

    /** Intentos de los que no se sabe si pagaron. */
    public int intentosSinDesenlace(DSLContext dsl, UUID ordenId) {
        return dsl.fetchCount(
                DSL.table(DSL.name("entregas", "intento_desembolso")),
                DSL.field("orden_desembolso_id", UUID.class).eq(ordenId),
                DSL.field("resultado", String.class).in("PENDIENTE", "TIMEOUT"));
    }
}
