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

    /**
     * Condicion 304 · la entrega se queda con cuando y cuanto se pago, copiado de su orden ya ACREDITADA (nunca de lo
     * prometido) y en la misma moneda. No pisa una fecha guardada.
     */
    public boolean guardarPagoEnLaEntrega(DSLContext dsl, UUID ordenId) {
        return dsl.execute(
                        """
                        UPDATE entregas.entrega_fondo e
                           SET fecha_entrega = o.acreditada_en, monto_efectivamente_entregado = o.monto
                          FROM entregas.orden_desembolso o
                         WHERE o.id = ? AND o.entrega_id = e.id AND o.estado = 'ACREDITADA' AND o.moneda = e.moneda
                           AND e.estado = 'ENTREGADA' AND e.fecha_entrega IS NULL""",
                        ordenId)
                == 1;
    }

    /**
     * La entrega deja de decir cuando y cuanto se pago (condicion 304): esa plata volvio, y el pago nuevo escribe lo suyo. Lo que
     * paso queda en la orden devuelta. Va con la entrega ya fuera de {@code ENTREGADA} y en la misma transaccion.
     */
    public boolean quitarElPagoDeLaEntrega(DSLContext dsl, UUID entregaId) {
        return dsl.execute(
                        """
                        UPDATE entregas.entrega_fondo SET fecha_entrega = NULL, monto_efectivamente_entregado = 0
                         WHERE id = ? AND estado = 'AUTORIZADA'""",
                        entregaId)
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

    /**
     * ¿Queda otro intento de la orden del que no se sepa si pago? Lo que volvio explica UN pago: el ya informado o, si ninguno se
     * informo, el del unico intento abierto. Liberar la entrega con otro sin aclarar permitiria pagarla dos veces (R-DES-10).
     */
    public boolean quedaOtroSinDesenlace(DSLContext dsl, UUID ordenId) {
        return dsl.fetchSingle("SELECT entregas.fn_des_queda_otro_sin_desenlace(?)", ordenId)
                .get(0, Boolean.class);
    }
}
