package bo.aportaya.tarifas.infraestructura;

import static bo.aportaya.tarifas.generado.Tables.FACTURA_ELECTRONICA;
import static bo.aportaya.tarifas.generado.Tables.PEDIDO_ANULACION_FACTURA;

import bo.aportaya.tarifas.dominio.PedidoDeAnulacion;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.jooq.SelectConditionStep;
import org.springframework.stereotype.Repository;

/** {@code tarifas.pedido_anulacion_factura}: se agrega y se resuelve una vez (R-TAR-33). La factura no se toca. */
@Repository
public class PedidoDeAnulacionRepositorio {

    /** La factura validada con ese correlativo, si es una sola. */
    public Optional<UUID> facturaValidada(DSLContext dsl, long numero, int sucursal, int puntoVenta) {
        var ids = dsl.select(FACTURA_ELECTRONICA.ID)
                .from(FACTURA_ELECTRONICA)
                .where(FACTURA_ELECTRONICA.NUMERO_FACTURA.eq(numero))
                .and(FACTURA_ELECTRONICA.SUCURSAL.eq((short) sucursal))
                .and(FACTURA_ELECTRONICA.PUNTO_VENTA.eq((short) puntoVenta))
                .and(FACTURA_ELECTRONICA.ESTADO_FISCAL.eq("VALIDADA"))
                .limit(2)
                .fetch(FACTURA_ELECTRONICA.ID);
        return ids.size() == 1 ? Optional.of(ids.getFirst()) : Optional.empty();
    }

    /** Agrega el pedido, o nada si la factura ya tiene uno vivo o la clave ya se uso: quien llama mira cual fue. */
    public boolean agregar(
            DSLContext dsl, UUID id, UUID facturaId, String motivo, UUID quien, OffsetDateTime ahora, UUID clave) {
        return dsl.insertInto(PEDIDO_ANULACION_FACTURA)
                        .set(PEDIDO_ANULACION_FACTURA.ID, id)
                        .set(PEDIDO_ANULACION_FACTURA.FACTURA_ID, facturaId)
                        .set(PEDIDO_ANULACION_FACTURA.MOTIVO, motivo)
                        .set(PEDIDO_ANULACION_FACTURA.PEDIDA_POR, quien)
                        .set(PEDIDO_ANULACION_FACTURA.PEDIDA_EN, ahora)
                        .set(PEDIDO_ANULACION_FACTURA.ESTADO, PedidoDeAnulacion.PEDIDA)
                        .set(PEDIDO_ANULACION_FACTURA.CLAVE_IDEMPOTENCIA, clave)
                        .onConflictDoNothing()
                        .execute()
                == 1;
    }

    /** Resuelve con la precondicion en la escritura: de dos a la vez, una sola. */
    public boolean resolver(DSLContext dsl, UUID id, String como, UUID quien, String motivo, OffsetDateTime ahora) {
        return dsl.update(PEDIDO_ANULACION_FACTURA)
                        .set(PEDIDO_ANULACION_FACTURA.ESTADO, como)
                        .set(PEDIDO_ANULACION_FACTURA.RESUELTA_POR, quien)
                        .set(PEDIDO_ANULACION_FACTURA.RESUELTA_EN, ahora)
                        .set(PEDIDO_ANULACION_FACTURA.MOTIVO_RECHAZO, motivo)
                        .where(PEDIDO_ANULACION_FACTURA.ID.eq(id))
                        .and(PEDIDO_ANULACION_FACTURA.ESTADO.eq(PedidoDeAnulacion.PEDIDA))
                        .execute()
                == 1;
    }

    public Optional<PedidoDeAnulacion> ver(DSLContext dsl, UUID id) {
        return uno(dsl, PEDIDO_ANULACION_FACTURA.ID.eq(id));
    }

    /** Para resolverlo: si otra persona lo esta resolviendo, espera y lo lee ya resuelto. */
    public Optional<PedidoDeAnulacion> verParaResolver(DSLContext dsl, UUID id) {
        return base(dsl, PEDIDO_ANULACION_FACTURA.ID.eq(id))
                .forUpdate()
                .of(PEDIDO_ANULACION_FACTURA)
                .fetchOptional(PedidoDeAnulacionRepositorio::mapear);
    }

    public Optional<PedidoDeAnulacion> porClave(DSLContext dsl, UUID clave) {
        return uno(dsl, PEDIDO_ANULACION_FACTURA.CLAVE_IDEMPOTENCIA.eq(clave));
    }

    /** Primero lo que espera una firma; despues, del mas nuevo al mas viejo. */
    public List<PedidoDeAnulacion> ultimos(DSLContext dsl, int cuantos) {
        return base(dsl, org.jooq.impl.DSL.noCondition())
                .orderBy(
                        PEDIDO_ANULACION_FACTURA
                                .ESTADO
                                .eq(PedidoDeAnulacion.PEDIDA)
                                .desc(),
                        PEDIDO_ANULACION_FACTURA.PEDIDA_EN.desc(),
                        PEDIDO_ANULACION_FACTURA.ID)
                .limit(cuantos)
                .fetch(PedidoDeAnulacionRepositorio::mapear);
    }

    private static Optional<PedidoDeAnulacion> uno(DSLContext dsl, Condition condicion) {
        return base(dsl, condicion).fetchOptional(PedidoDeAnulacionRepositorio::mapear);
    }

    private static SelectConditionStep<Record> base(DSLContext dsl, Condition condicion) {
        return dsl.select(PEDIDO_ANULACION_FACTURA.fields())
                .select(
                        FACTURA_ELECTRONICA.NUMERO_FACTURA,
                        FACTURA_ELECTRONICA.SUCURSAL,
                        FACTURA_ELECTRONICA.PUNTO_VENTA,
                        FACTURA_ELECTRONICA.FECHA_EMISION,
                        FACTURA_ELECTRONICA.MONTO_TOTAL,
                        FACTURA_ELECTRONICA.MONEDA)
                .from(PEDIDO_ANULACION_FACTURA)
                .join(FACTURA_ELECTRONICA)
                .on(FACTURA_ELECTRONICA.ID.eq(PEDIDO_ANULACION_FACTURA.FACTURA_ID))
                .where(condicion);
    }

    private static PedidoDeAnulacion mapear(Record r) {
        return new PedidoDeAnulacion(
                r.get(PEDIDO_ANULACION_FACTURA.ID),
                new PedidoDeAnulacion.Factura(
                        r.get(PEDIDO_ANULACION_FACTURA.FACTURA_ID),
                        r.get(FACTURA_ELECTRONICA.NUMERO_FACTURA),
                        r.get(FACTURA_ELECTRONICA.SUCURSAL),
                        r.get(FACTURA_ELECTRONICA.PUNTO_VENTA),
                        r.get(FACTURA_ELECTRONICA.FECHA_EMISION),
                        r.get(FACTURA_ELECTRONICA.MONTO_TOTAL),
                        r.get(FACTURA_ELECTRONICA.MONEDA)),
                r.get(PEDIDO_ANULACION_FACTURA.MOTIVO),
                r.get(PEDIDO_ANULACION_FACTURA.ESTADO),
                r.get(PEDIDO_ANULACION_FACTURA.PEDIDA_POR),
                r.get(PEDIDO_ANULACION_FACTURA.PEDIDA_EN),
                Optional.ofNullable(r.get(PEDIDO_ANULACION_FACTURA.RESUELTA_POR)),
                Optional.ofNullable(r.get(PEDIDO_ANULACION_FACTURA.RESUELTA_EN)),
                Optional.ofNullable(r.get(PEDIDO_ANULACION_FACTURA.MOTIVO_RECHAZO)));
    }
}
