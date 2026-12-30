package bo.aportaya.tarifas.infraestructura;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/**
 * {@code devolucion_comision} y {@code nota_credito_debito}.
 *
 * <p>La plata y el papel van atados: devolver sin nota de credito deja una factura
 * declarando un ingreso que ya no existe, y eso lo paga la plataforma en impuestos.
 */
@Component
public class DevolucionRepositorio {

    public Dinero devueltoDe(DSLContext dsl, UUID devengoId, Moneda moneda) {
        BigDecimal suma = dsl.select(
                        DSL.coalesce(DSL.sum(DSL.field("monto_devuelto", BigDecimal.class)), BigDecimal.ZERO))
                .from(DSL.table(DSL.name("tarifas", "devolucion_comision")))
                .where(DSL.field("devengo_id", UUID.class)
                        .eq(devengoId)
                        .and(DSL.field("estado", String.class).eq("EJECUTADA")))
                .fetchOne(0, BigDecimal.class);
        return Dinero.de(suma, moneda);
    }

    /**
     * R-TAR-11 y R-TAR-18 · serializa toda devolucion del mismo devengo: dos pedidos simultaneos (reintentos con la
     * misma clave o pedidos distintos) se ponen en fila, y el segundo calcula el tope viendo lo que dejo el primero.
     *
     * <p>Es un candado consultivo de transaccion y no {@code FOR UPDATE}: {@code devengo_comision} es append-only y
     * {@code svc_tarifas} no tiene UPDATE, sin el cual PostgreSQL rechaza el {@code FOR UPDATE}. La MISMA clave de
     * texto la toma {@code fn_tar_validar_devolucion} en la base, asi que el tope se sostiene aunque alguien escriba
     * salteando este caso de uso (regla 91.2). Si se cambia aca, se cambia alla.
     */
    public void bloquearDevengo(DSLContext dsl, UUID devengoId) {
        dsl.execute(
                "SELECT pg_advisory_xact_lock(hashtextextended(?, 0::bigint))",
                "tarifas.devolucion_comision|devengo|" + devengoId);
    }

    /** La devolucion que ya uso esa clave sobre ese devengo, si la hay (R-TAR-18). */
    public Optional<Devolucion> porClave(DSLContext dsl, UUID devengoId, String clave, Moneda moneda) {
        return seleccionar(dsl, moneda)
                .where(DSL.field("devengo_id", UUID.class).eq(devengoId))
                .and(DSL.field("clave_idempotencia", String.class).eq(clave))
                .fetchOptional(f -> aDevolucion(f, moneda));
    }

    /** La devolucion con ese id, de cualquier devengo (el segundo paso la busca solo por su id). */
    public Optional<Devolucion> porId(DSLContext dsl, UUID id) {
        UUID devengo = dsl.select(DSL.field("devengo_id", UUID.class))
                .from(DSL.table(DSL.name("tarifas", "devolucion_comision")))
                .where(DSL.field("id", UUID.class).eq(id))
                .fetchOne(0, UUID.class);
        if (devengo == null) {
            return Optional.empty();
        }
        String moneda = dsl.select(DSL.field("moneda", String.class))
                .from(DSL.table(DSL.name("tarifas", "devengo_comision")))
                .where(DSL.field("id", UUID.class).eq(devengo))
                .fetchOne(0, String.class);
        return seleccionar(dsl, Moneda.valueOf(moneda))
                .where(DSL.field("id", UUID.class).eq(id))
                .fetchOptional(f -> aDevolucion(f, Moneda.valueOf(moneda)));
    }

    private org.jooq.SelectJoinStep<? extends org.jooq.Record> seleccionar(DSLContext dsl, Moneda moneda) {
        return dsl.select(
                        DSL.field("id", UUID.class),
                        DSL.field("devengo_id", UUID.class),
                        DSL.field("solicitada_por", UUID.class),
                        DSL.field("autorizada_por", UUID.class),
                        DSL.field("monto_devuelto", BigDecimal.class),
                        DSL.field("solicitada_en", OffsetDateTime.class),
                        DSL.field("ejecutada_en", OffsetDateTime.class),
                        DSL.field("estado", String.class),
                        DSL.field("motivo", String.class),
                        DSL.field("detalle", String.class),
                        DSL.field("forma", String.class),
                        DSL.field("reclamo_id", UUID.class))
                .from(DSL.table(DSL.name("tarifas", "devolucion_comision")));
    }

    private static Devolucion aDevolucion(org.jooq.Record f, Moneda moneda) {
        return new Devolucion(
                f.get("id", UUID.class),
                f.get("devengo_id", UUID.class),
                f.get("solicitada_por", UUID.class),
                f.get("autorizada_por", UUID.class),
                Dinero.de(f.get("monto_devuelto", BigDecimal.class), moneda),
                f.get("solicitada_en", OffsetDateTime.class),
                f.get("ejecutada_en", OffsetDateTime.class),
                f.get("estado", String.class),
                f.get("motivo", String.class),
                f.get("detalle", String.class),
                f.get("forma", String.class),
                Optional.ofNullable(f.get("reclamo_id", UUID.class)));
    }

    /**
     * Lo devuelto del devengo ANTES de esa devolucion (por orden de ejecucion, desempate por id): con eso el
     * reintento recalcula si la devolucion original fue total, sin guardar una copia del flag.
     */
    public Dinero devueltoAntesDe(DSLContext dsl, UUID devengoId, Devolucion devolucion) {
        BigDecimal suma = dsl.select(
                        DSL.coalesce(DSL.sum(DSL.field("monto_devuelto", BigDecimal.class)), BigDecimal.ZERO))
                .from(DSL.table(DSL.name("tarifas", "devolucion_comision")))
                .where(DSL.field("devengo_id", UUID.class).eq(devengoId))
                .and(DSL.field("estado", String.class).eq("EJECUTADA"))
                .and(DSL.row(DSL.field("ejecutada_en", OffsetDateTime.class), DSL.field("id", UUID.class))
                        .lt(devolucion.ejecutadaEn(), devolucion.id()))
                .fetchOne(0, BigDecimal.class);
        return Dinero.de(suma, devolucion.monto().moneda());
    }

    /** La nota de credito que respalda esa devolucion, si se emitio. */
    public Optional<Nota> notaDe(DSLContext dsl, UUID devolucionId) {
        return dsl.select(DSL.field("id", UUID.class), DSL.field("cuf", String.class))
                .from(DSL.table(DSL.name("tarifas", "nota_credito_debito")))
                .where(DSL.field("devolucion_comision_id", UUID.class).eq(devolucionId))
                .fetchOptional(f -> new Nota(f.get("id", UUID.class), f.get("cuf", String.class)));
    }

    /**
     * Escribe la SOLICITUD de devolucion con su clave: queda {@code SOLICITADA}, sin autorizante y sin ejecutar (cuatro
     * ojos, P-13). Si la clave ya esta usada sobre ese devengo, NO escribe y devuelve vacio: {@code ON CONFLICT DO
     * NOTHING} captura la violacion de {@code uq_devolucion_comision_clave} sin abortar la transaccion, y quien llama
     * responde con la solicitud original (mismo id).
     */
    public Optional<UUID> solicitar(
            DSLContext dsl,
            UUID devengoId,
            UUID solicitadaPor,
            String motivo,
            String detalle,
            Dinero monto,
            String forma,
            UUID reclamoId,
            String claveIdempotencia,
            OffsetDateTime ahora) {

        UUID id = UUID.randomUUID();
        var clave = DSL.field("clave_idempotencia", String.class);
        return dsl.insertInto(DSL.table(DSL.name("tarifas", "devolucion_comision")))
                .set(DSL.field("id", UUID.class), id)
                .set(DSL.field("devengo_id", UUID.class), devengoId)
                .set(DSL.field("reclamo_id", UUID.class), reclamoId)
                .set(DSL.field("solicitada_por", UUID.class), solicitadaPor)
                .set(DSL.field("motivo", String.class), motivo)
                .set(DSL.field("detalle", String.class), detalle)
                .set(DSL.field("monto_devuelto", BigDecimal.class), monto.monto())
                .set(DSL.field("forma", String.class), forma)
                .set(DSL.field("estado", String.class), "SOLICITADA")
                .set(DSL.field("solicitada_en", OffsetDateTime.class), ahora)
                .set(clave, claveIdempotencia)
                // El predicado repite el del indice parcial: sin el, PostgreSQL no lo elige como arbitro.
                .onConflict(DSL.field("devengo_id", UUID.class), clave)
                .where(clave.isNotNull())
                .doNothing()
                .returningResult(DSL.field("id", UUID.class))
                .fetchOptional(r -> r.value1());
    }

    /**
     * El segundo acto: la autoriza OTRA persona y se ejecuta. La precondicion de estado va en el UPDATE (regla 96.3.2):
     * si dos peticiones la autorizan a la vez, una sola modifica la fila; devuelve {@code false} a la otra.
     */
    public boolean ejecutar(DSLContext dsl, UUID id, UUID autorizadaPor, OffsetDateTime ahora) {
        return dsl.update(DSL.table(DSL.name("tarifas", "devolucion_comision")))
                        .set(DSL.field("autorizada_por", UUID.class), autorizadaPor)
                        .set(DSL.field("estado", String.class), "EJECUTADA")
                        .set(DSL.field("ejecutada_en", OffsetDateTime.class), ahora)
                        .where(DSL.field("id", UUID.class).eq(id))
                        .and(DSL.field("estado", String.class).eq("SOLICITADA"))
                        .execute()
                == 1;
    }

    public record Devolucion(
            UUID id,
            UUID devengoId,
            UUID solicitadaPor,
            UUID autorizadaPor,
            Dinero monto,
            OffsetDateTime solicitadaEn,
            OffsetDateTime ejecutadaEn,
            String estado,
            String motivo,
            String detalle,
            String forma,
            Optional<UUID> reclamoId) {}

    public record Nota(UUID id, String cuf) {}

    /**
     * La factura del devengo, si tiene. Sin ella no hay nota de credito que emitir.
     *
     * <p>REV1-R2-01: se lee COMO SISTEMA, acotado a la factura de ESTE devengo. {@code factura_electronica} tiene RLS
     * que solo deja ver a BACKOFFICE, CUMPLIMIENTO, AUDITOR o al sistema, y quien autoriza reversos
     * ({@code REVERSO_AUTORIZAR}) es otro rol: con su contexto la factura quedaba invisible y la devolucion salia sin
     * nota de credito. No se amplia la politica para ese rol: le abriria toda la tabla en cualquier lectura; aca la
     * lectura es una sola fila, dentro de un caso de uso que ya exigio el permiso.
     */
    public Optional<Factura> facturaDe(DSLContext dsl, UUID devengoId) {
        return Datos.comoSistema(dsl, () -> dsl.select(
                        DSL.field("id", UUID.class),
                        DSL.field("cuf", String.class),
                        DSL.field("estado_fiscal", String.class),
                        DSL.field("lote_envio_sin_id", UUID.class),
                        DSL.field("monto_total", BigDecimal.class),
                        DSL.field("monto_iva", BigDecimal.class),
                        DSL.field("moneda", String.class))
                .from(DSL.table(DSL.name("tarifas", "factura_electronica")))
                .where(DSL.field("devengo_id", UUID.class).eq(devengoId))
                .fetchOptional(f -> new Factura(
                        f.get("id", UUID.class),
                        f.get("cuf", String.class),
                        f.get("estado_fiscal", String.class),
                        f.get("lote_envio_sin_id", UUID.class),
                        Dinero.de(
                                f.get("monto_total", BigDecimal.class), Moneda.valueOf(f.get("moneda", String.class))),
                        Dinero.de(
                                f.get("monto_iva", BigDecimal.class), Moneda.valueOf(f.get("moneda", String.class))))));
    }

    public UUID emitirNotaDeCredito(
            DSLContext dsl,
            UUID facturaId,
            UUID devolucionId,
            String motivo,
            Dinero monto,
            Dinero montoIva,
            String cuf,
            OffsetDateTime ahora) {

        UUID id = UUID.randomUUID();
        dsl.insertInto(DSL.table(DSL.name("tarifas", "nota_credito_debito")))
                .set(DSL.field("id", UUID.class), id)
                .set(DSL.field("factura_id", UUID.class), facturaId)
                .set(DSL.field("devolucion_comision_id", UUID.class), devolucionId)
                .set(DSL.field("tipo", String.class), "CREDITO")
                .set(DSL.field("motivo", String.class), motivo)
                .set(DSL.field("monto", BigDecimal.class), monto.monto())
                .set(DSL.field("monto_iva", BigDecimal.class), montoIva.monto())
                .set(DSL.field("cuf", String.class), cuf)
                .set(DSL.field("fecha_emision", OffsetDateTime.class), ahora)
                .set(DSL.field("estado_fiscal", String.class), "VALIDADA")
                .execute();
        return id;
    }

    public record Factura(
            UUID id, String cuf, String estadoFiscal, UUID loteEnvioId, Dinero montoTotal, Dinero montoIva) {}
}
