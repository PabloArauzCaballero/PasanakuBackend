package bo.aportaya.entregas.infraestructura;

import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/**
 * {@code orden_desembolso} y {@code intento_desembolso}.
 *
 * <p>Una orden viva por entrega (R-DES-01) y ninguna a cuenta sin verificar (R-DES-02,
 * {@code tg_orden_desembolso_cuenta_verificada}). Las dos las sostiene la base: enviar
 * dos ordenes de la misma entrega es pagar dos veces, y no se descubre hasta que
 * alguien concilia el extracto.
 */
@Component
public class DesembolsoRepositorio {

    public static final String DEVUELTA = "DEVUELTA_POR_BANCO";

    public Optional<Orden> porClave(DSLContext dsl, UUID entregaId, String clave) {
        return dsl.select(campos())
                .from(DSL.table(DSL.name("entregas", "orden_desembolso")))
                .where(DSL.field("entrega_id", UUID.class)
                        .eq(entregaId)
                        .and(DSL.field("clave_idempotencia", String.class).eq(clave)))
                .fetchOptional(this::aOrden);
    }

    /**
     * La orden VIVA de una entrega, si la hay: la que {@code uq_orden_desembolso_viva_de_entrega} cuenta (todo estado que
     * no sea RECHAZADA, FALLIDA, REVERSADA, CANCELADA ni DEVUELTA_POR_BANCO; R10-18). El indice es la barrera; esto solo da el mensaje del
     * contrato antes.
     */
    public Optional<Orden> vivaDe(DSLContext dsl, UUID entregaId) {
        return dsl.select(campos())
                .from(DSL.table(DSL.name("entregas", "orden_desembolso")))
                .where(DSL.field("entrega_id", UUID.class)
                        .eq(entregaId)
                        .and(DSL.field("estado", String.class)
                                .notIn("RECHAZADA", "FALLIDA", "REVERSADA", "CANCELADA", "DEVUELTA_POR_BANCO")))
                .fetchOptional(this::aOrden);
    }

    /**
     * R10-43 · ¿hay en la entrega una orden ya liberada (CANCELADA, RECHAZADA o DEVUELTA_POR_BANCO) cuyo pago informo el proveedor y cuya
     * incidencia sigue abierta? Mientras una persona no lo concilie, emitir otra orden puede ser pagar dos veces.
     */
    public boolean pagoSinConciliar(DSLContext dsl, UUID entregaId) {
        return dsl.fetchExists(DSL.selectOne()
                .from(DSL.table(DSL.name("entregas", "orden_desembolso")).as("o"))
                .where(DSL.field(DSL.name("o", "entrega_id"), UUID.class).eq(entregaId))
                .and(DSL.field(DSL.name("o", "estado"), String.class)
                        .in("CANCELADA", "RECHAZADA", "DEVUELTA_POR_BANCO"))
                .and(DSL.field(DSL.name("o", "referencia_proveedor"), String.class)
                        .isNotNull())
                .and(DSL.exists(DSL.selectOne()
                        .from(DSL.table(DSL.name("entregas", "incidencia_entrega"))
                                .as("i"))
                        .where(DSL.field(DSL.name("i", "entrega_id"), UUID.class)
                                .eq(entregaId))
                        .and(DSL.field(DSL.name("i", "estado"), String.class).in("ABIERTA", "EN_GESTION", "ESCALADA"))
                        .and(DSL.condition(
                                "i.evidencias @> jsonb_build_array(jsonb_build_object('ordenId', o.id::text))")))));
    }

    /**
     * D35 · las ordenes de ese proveedor que todavia esperan su desenlace y llevan al menos {@code demora} creadas. Solo
     * lo lee el simulador de ACH (local/test); la orden se resuelve por el aviso firmado, nunca por un UPDATE.
     */
    public List<OrdenEsperando> esperandoAviso(
            DSLContext dsl, UUID proveedorId, OffsetDateTime creadasAntesDe, int limite) {
        var campos = new java.util.ArrayList<org.jooq.Field<?>>(campos());
        campos.add(DSL.field("creada_en", OffsetDateTime.class));
        return dsl.select(campos)
                .from(DSL.table(DSL.name("entregas", "orden_desembolso")))
                .where(DSL.field("proveedor_id", UUID.class).eq(proveedorId))
                .and(DSL.field("estado", String.class).in("CREADA", "ENVIADA_A_PROVEEDOR", "EN_PROCESO"))
                .and(DSL.field("creada_en", OffsetDateTime.class).le(creadasAntesDe))
                .orderBy(DSL.field("creada_en"), DSL.field("id"))
                .limit(limite)
                .fetch(f -> new OrdenEsperando(aOrden(f), f.get("creada_en", OffsetDateTime.class)));
    }

    public record OrdenEsperando(Orden orden, OffsetDateTime creadaEn) {}

    public Optional<Orden> ver(DSLContext dsl, UUID id) {
        return dsl.select(campos())
                .from(DSL.table(DSL.name("entregas", "orden_desembolso")))
                .where(DSL.field("id", UUID.class).eq(id))
                .fetchOptional(this::aOrden);
    }

    /** Con candado: dos corridas del motor no procesan la misma orden a la vez. */
    public Optional<Orden> bloquear(DSLContext dsl, UUID id) {
        return dsl.select(campos())
                .from(DSL.table(DSL.name("entregas", "orden_desembolso")))
                .where(DSL.field("id", UUID.class).eq(id))
                .forUpdate()
                .fetchOptional(this::aOrden);
    }

    public UUID emitir(
            DSLContext dsl,
            UUID entregaId,
            UUID proveedorId,
            UUID cuentaDestinoId,
            Dinero monto,
            String glosa,
            String clave) {

        UUID id = UUID.randomUUID();
        dsl.insertInto(DSL.table(DSL.name("entregas", "orden_desembolso")))
                .set(DSL.field("id", UUID.class), id)
                .set(DSL.field("entrega_id", UUID.class), entregaId)
                .set(DSL.field("proveedor_id", UUID.class), proveedorId)
                .set(DSL.field("cuenta_destino_id", UUID.class), cuentaDestinoId)
                .set(DSL.field("monto", BigDecimal.class), monto.monto())
                .set(DSL.field("moneda", String.class), monto.moneda().name())
                .set(DSL.field("estado", String.class), "CREADA")
                .set(DSL.field("glosa", String.class), glosa)
                .set(DSL.field("clave_idempotencia", String.class), clave)
                .execute();
        return id;
    }

    public boolean cambiarEstado(DSLContext dsl, UUID id, List<String> desde, String hacia) {
        return dsl.update(DSL.table(DSL.name("entregas", "orden_desembolso")))
                        .set(DSL.field("estado", String.class), hacia)
                        .where(DSL.field("id", UUID.class)
                                .eq(id)
                                .and(DSL.field("estado", String.class).in(desde)))
                        .execute()
                == 1;
    }

    /** Desde una orden viva; R10-37 la usa tambien desde RETENIDA (el trigger vuelve a mirar la cuenta). */
    public boolean acreditar(
            DSLContext dsl, UUID id, String referenciaProveedor, OffsetDateTime ahora, List<String> desde) {
        return dsl.update(DSL.table(DSL.name("entregas", "orden_desembolso")))
                        .set(DSL.field("estado", String.class), "ACREDITADA")
                        .set(DSL.field("referencia_proveedor", String.class), referenciaProveedor)
                        .set(DSL.field("acreditada_en", OffsetDateTime.class), ahora)
                        // R10-40: desde ANULACION_PENDIENTE la anulacion queda sin efecto
                        // (ck_orden_desembolso_anulada).
                        .setNull(DSL.field("anulada_por", UUID.class))
                        .setNull(DSL.field("anulada_en", OffsetDateTime.class))
                        .setNull(DSL.field("motivo_anulacion", String.class))
                        .where(DSL.field("id", UUID.class)
                                .eq(id)
                                .and(DSL.field("estado", String.class).in(desde)))
                        .execute()
                == 1;
    }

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
    public boolean devueltaDeEsaCuenta(
            DSLContext dsl, UUID entregaId, UUID cuentaId, java.util.Collection<String> motivos) {
        return dsl.fetchExists(DSL.selectOne()
                .from(DSL.table(DSL.name("entregas", "orden_desembolso")))
                .where(DSL.field("entrega_id", UUID.class).eq(entregaId))
                .and(DSL.field("cuenta_destino_id", UUID.class).eq(cuentaId))
                .and(DSL.field("estado", String.class).eq(DEVUELTA))
                .and(DSL.field("motivo_devolucion", String.class).in(motivos)));
    }

    /** Intentos de los que no se sabe si pagaron. */
    public int intentosSinDesenlace(DSLContext dsl, UUID ordenId) {
        return dsl.fetchCount(
                DSL.table(DSL.name("entregas", "intento_desembolso")),
                DSL.field("orden_desembolso_id", UUID.class).eq(ordenId),
                DSL.field("resultado", String.class).in("PENDIENTE", "TIMEOUT"));
    }

    /**
     * Cierra el intento que estaba en curso con lo que contesto el proveedor.
     *
     * <p>Un intento es **una fila**: la que se abre al enviar la orden es la misma que
     * se cierra al recibir la respuesta. Agregar otra al contestar convertiria un
     * intento en dos, y el conteo que decide si se reintenta dejaria de significar algo.
     */
    public Optional<Integer> cerrarIntentoPendiente(
            DSLContext dsl,
            UUID ordenId,
            OffsetDateTime finalizado,
            String resultado,
            String codigoError,
            String mensajeProveedor,
            OffsetDateTime reintentableEn) {

        var pendiente = dsl.select(DSL.field("id", UUID.class), DSL.field("numero_intento", Short.class))
                .from(DSL.table(DSL.name("entregas", "intento_desembolso")))
                .where(DSL.field("orden_desembolso_id", UUID.class)
                        .eq(ordenId)
                        .and(DSL.field("resultado", String.class).eq("PENDIENTE")))
                .orderBy(DSL.field("numero_intento").desc())
                .limit(1)
                .fetchOptional();
        if (pendiente.isEmpty()) {
            return Optional.empty();
        }
        dsl.update(DSL.table(DSL.name("entregas", "intento_desembolso")))
                .set(DSL.field("finalizado_en", OffsetDateTime.class), finalizado)
                .set(DSL.field("resultado", String.class), resultado)
                .set(DSL.field("codigo_error", String.class), codigoError)
                .set(DSL.field("mensaje_proveedor", String.class), mensajeProveedor)
                .set(DSL.field("reintentable_en", OffsetDateTime.class), reintentableEn)
                .where(DSL.field("id", UUID.class).eq(pendiente.get().get("id", UUID.class)))
                .execute();
        return Optional.of((int) pendiente.get().get("numero_intento", Short.class));
    }

    public int intentosDe(DSLContext dsl, UUID ordenId) {
        return dsl.fetchCount(
                DSL.table(DSL.name("entregas", "intento_desembolso")),
                DSL.field("orden_desembolso_id", UUID.class).eq(ordenId));
    }

    public UUID registrarIntento(
            DSLContext dsl,
            UUID ordenId,
            int numero,
            OffsetDateTime iniciado,
            OffsetDateTime finalizado,
            String resultado,
            String codigoError,
            String mensajeProveedor,
            OffsetDateTime reintentableEn) {

        UUID id = UUID.randomUUID();
        dsl.insertInto(DSL.table(DSL.name("entregas", "intento_desembolso")))
                .set(DSL.field("id", UUID.class), id)
                .set(DSL.field("orden_desembolso_id", UUID.class), ordenId)
                .set(DSL.field("numero_intento", Short.class), (short) numero)
                .set(DSL.field("iniciado_en", OffsetDateTime.class), iniciado)
                .set(DSL.field("finalizado_en", OffsetDateTime.class), finalizado)
                .set(DSL.field("resultado", String.class), resultado)
                .set(DSL.field("codigo_error", String.class), codigoError)
                .set(DSL.field("mensaje_proveedor", String.class), mensajeProveedor)
                .set(DSL.field("reintentable_en", OffsetDateTime.class), reintentableEn)
                .execute();
        return id;
    }

    private List<org.jooq.Field<?>> campos() {
        return List.of(
                DSL.field("id", UUID.class),
                DSL.field("entrega_id", UUID.class),
                DSL.field("proveedor_id", UUID.class),
                DSL.field("cuenta_destino_id", UUID.class),
                DSL.field("monto", BigDecimal.class),
                DSL.field("moneda", String.class),
                DSL.field("estado", String.class),
                DSL.field("clave_idempotencia", String.class));
    }

    private Orden aOrden(org.jooq.Record f) {
        return new Orden(
                f.get("id", UUID.class),
                f.get("entrega_id", UUID.class),
                f.get("proveedor_id", UUID.class),
                f.get("cuenta_destino_id", UUID.class),
                Dinero.de(f.get("monto", BigDecimal.class), Moneda.valueOf(f.get("moneda", String.class))),
                f.get("estado", String.class),
                f.get("clave_idempotencia", String.class));
    }

    public record Orden(
            UUID id,
            UUID entregaId,
            UUID proveedorId,
            UUID cuentaDestinoId,
            Dinero monto,
            String estado,
            String claveIdempotencia) {}
}
