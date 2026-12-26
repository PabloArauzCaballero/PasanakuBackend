package bo.aportaya.nucleofinanciero.infraestructura;

import bo.aportaya.nucleofinanciero.dominio.puertos.ProveedorDeRecargas.CobroQr;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/** {@code orden_recarga}: el pedido de ingreso de fondos y su ciclo. */
@Component
public class OrdenRecargaRepositorio {

    public UUID crear(
            DSLContext dsl,
            UUID cuentaId,
            Optional<UUID> instrumentoId,
            Dinero bruto,
            Dinero costoProveedor,
            Dinero acreditado,
            String claveIdempotencia,
            String medio,
            Optional<UUID> cotizacionId,
            OffsetDateTime ahora,
            OffsetDateTime expiraEn) {

        UUID id = UUID.randomUUID();
        dsl.insertInto(DSL.table(DSL.name("nucleo_financiero", "orden_recarga")))
                .set(DSL.field("id", UUID.class), id)
                .set(DSL.field("cuenta_billetera_id", UUID.class), cuentaId)
                .set(DSL.field("instrumento_fondeo_id", UUID.class), instrumentoId.orElse(null))
                .set(DSL.field("monto_bruto", BigDecimal.class), bruto.monto())
                .set(DSL.field("costo_proveedor", BigDecimal.class), costoProveedor.monto())
                .set(DSL.field("monto_acreditado", BigDecimal.class), acreditado.monto())
                .set(DSL.field("moneda", String.class), bruto.moneda().name())
                .set(DSL.field("estado", String.class), "PENDIENTE")
                .set(DSL.field("medio", String.class), medio)
                .set(DSL.field("cotizacion_id", UUID.class), cotizacionId.orElse(null))
                .set(DSL.field("clave_idempotencia", String.class), claveIdempotencia)
                .set(DSL.field("solicitada_en", OffsetDateTime.class), ahora)
                .set(DSL.field("expira_en", OffsetDateTime.class), expiraEn)
                .execute();
        return id;
    }

    public Optional<Orden> ver(DSLContext dsl, UUID ordenId) {
        return consultar(dsl, ordenId, false);
    }

    public Optional<Orden> bloquear(DSLContext dsl, UUID ordenId) {
        return consultar(dsl, ordenId, true);
    }

    private Optional<Orden> consultar(DSLContext dsl, UUID ordenId, boolean bloquear) {
        var consulta = dsl.select(
                        DSL.field("id", UUID.class),
                        DSL.field("cuenta_billetera_id", UUID.class),
                        DSL.field("monto_bruto", BigDecimal.class),
                        DSL.field("monto_acreditado", BigDecimal.class),
                        DSL.field("moneda", String.class),
                        DSL.field("estado", String.class),
                        DSL.field("transaccion_id", UUID.class),
                        DSL.field("referencia_externa", String.class),
                        DSL.field("instrumento_fondeo_id", UUID.class),
                        DSL.field("medio", String.class),
                        DSL.field("cotizacion_id", UUID.class),
                        DSL.field("solicitada_en", OffsetDateTime.class),
                        DSL.field("expira_en", OffsetDateTime.class))
                .from(DSL.table(DSL.name("nucleo_financiero", "orden_recarga")))
                .where(DSL.field("id", UUID.class).eq(ordenId));
        Record fila = bloquear ? consulta.forUpdate().fetchOne() : consulta.fetchOne();
        return Optional.ofNullable(fila).map(f -> {
            Moneda moneda = Moneda.valueOf(f.get("moneda", String.class));
            return new Orden(
                    f.get("id", UUID.class),
                    f.get("cuenta_billetera_id", UUID.class),
                    Dinero.de(f.get("monto_bruto", BigDecimal.class), moneda),
                    Dinero.de(f.get("monto_acreditado", BigDecimal.class), moneda),
                    f.get("estado", String.class),
                    enUtc(f.get("solicitada_en", OffsetDateTime.class)),
                    enUtc(f.get("expira_en", OffsetDateTime.class)),
                    f.get("transaccion_id", UUID.class),
                    f.get("referencia_externa", String.class),
                    Optional.ofNullable(f.get("instrumento_fondeo_id", UUID.class)),
                    f.get("medio", String.class),
                    Optional.ofNullable(f.get("cotizacion_id", UUID.class)));
        });
    }

    /**
     * R-BIL-06, scope de {@code uq_recarga_idem (cuenta_billetera_id, clave_idempotencia)}.
     *
     * <p>Sin el {@code cuenta_billetera_id} en el {@code WHERE}, dos titulares distintos
     * que coincidan en la clave comparten orden: el segundo recibe la recarga del
     * primero en vez de la suya.
     */
    public void bloquearIdempotencia(DSLContext dsl, UUID cuentaId, String clave) {
        BloqueoDeIdempotencia.tomar(dsl, "orden_recarga", cuentaId.toString(), clave);
    }

    /**
     * El mismo instante, siempre en UTC. La base devuelve el desplazamiento de la sesion
     * (por ejemplo -04:00), y repetir una solicitud tiene que devolver la misma respuesta
     * que la primera vez, no la misma hora escrita distinto.
     */
    private static OffsetDateTime enUtc(OffsetDateTime instante) {
        return instante == null ? null : instante.withOffsetSameInstant(java.time.ZoneOffset.UTC);
    }

    /**
     * La orden de esa clave <b>en esa billetera</b>: la unicidad es {@code (cuenta, clave)}
     * (R-BIL-06). Buscar solo por clave devolveria la orden de otra persona que usara el
     * mismo valor, o reventaria con dos filas.
     */
    /**
     * Lo que las ordenes PENDIENTES y todavia vigentes de la cuenta van a acreditar si se pagan: una orden vencida por
     * el reloj ya no se puede acreditar (la confirmacion exige liquidarse antes de {@code expira_en}).
     */
    public java.math.BigDecimal pendienteDeAcreditar(DSLContext dsl, UUID cuentaId, OffsetDateTime ahora) {
        return dsl.select(DSL.coalesce(
                        DSL.sum(DSL.field("monto_acreditado", java.math.BigDecimal.class)), java.math.BigDecimal.ZERO))
                .from(DSL.table(DSL.name("nucleo_financiero", "orden_recarga")))
                .where(DSL.field("cuenta_billetera_id", UUID.class).eq(cuentaId))
                .and(DSL.field("estado").eq("PENDIENTE"))
                .and(DSL.field("expira_en", OffsetDateTime.class).gt(ahora))
                .fetchOne(0, java.math.BigDecimal.class);
    }

    public Optional<UUID> porClaveIdempotencia(DSLContext dsl, UUID cuentaId, String clave) {
        return Optional.ofNullable(dsl.select(DSL.field("id", UUID.class))
                .from(DSL.table(DSL.name("nucleo_financiero", "orden_recarga")))
                .where(DSL.field("cuenta_billetera_id", UUID.class).eq(cuentaId))
                .and(DSL.field("clave_idempotencia").eq(clave))
                .fetchOne(DSL.field("id", UUID.class)));
    }

    /** La transaccion que acredito la orden, si ya se acredito (para repetir la respuesta original). */
    public Optional<UUID> transaccionDe(DSLContext dsl, UUID ordenId) {
        return Optional.ofNullable(dsl.select(DSL.field("transaccion_id", UUID.class))
                .from(DSL.table(DSL.name("nucleo_financiero", "orden_recarga")))
                .where(DSL.field("id", UUID.class).eq(ordenId))
                .fetchOne(DSL.field("transaccion_id", UUID.class)));
    }

    /** El proveedor rechazo en firme: la orden se cierra, el libro no se toca. */
    public boolean rechazar(DSLContext dsl, UUID ordenId) {
        return dsl.update(DSL.table(DSL.name("nucleo_financiero", "orden_recarga")))
                        .set(DSL.field("estado", String.class), "RECHAZADA")
                        .where(DSL.field("id", UUID.class).eq(ordenId))
                        .and(DSL.field("estado").eq("PENDIENTE"))
                        .execute()
                > 0;
    }

    public Dinero saldoDeLaAcreditacion(DSLContext dsl, Orden orden) {
        BigDecimal saldo = dsl.select(DSL.field("saldo_disponible_posterior", BigDecimal.class))
                .from(DSL.table(DSL.name("nucleo_financiero", "movimiento_billetera")))
                .where(DSL.field("transaccion_id", UUID.class).eq(orden.transaccionId()))
                .and(DSL.field("cuenta_billetera_id", UUID.class).eq(orden.cuentaId()))
                .and(DSL.field("sentido", String.class).eq("CREDITO"))
                .fetchSingle(DSL.field("saldo_disponible_posterior", BigDecimal.class));
        return Dinero.de(saldo, orden.bruto().moneda());
    }

    /**
     * Acredita la orden, **solo si nadie la acredito ni la cerro**. Vencida tambien vale: la persona pago (CU-174).
     *
     * <p>El estado en el {@code WHERE} es lo que impide acreditar dos veces
     * cuando el proveedor reenvia la confirmacion: sin el, el mismo pago sumaria saldo
     * dos veces y no habria forma de saber cual de los dos fue el bueno.
     */
    public boolean acreditar(
            DSLContext dsl, UUID ordenId, UUID transaccionId, String referenciaExterna, OffsetDateTime ahora) {
        return dsl.update(DSL.table(DSL.name("nucleo_financiero", "orden_recarga")))
                        .set(DSL.field("estado", String.class), "ACREDITADA")
                        .set(DSL.field("transaccion_id", UUID.class), transaccionId)
                        .set(DSL.field("referencia_externa", String.class), referenciaExterna)
                        .set(DSL.field("acreditada_en", OffsetDateTime.class), ahora)
                        .where(DSL.field("id", UUID.class).eq(ordenId))
                        .and(DSL.field("estado", String.class).in("PENDIENTE", "EXPIRADA"))
                        .execute()
                > 0;
    }

    /** Si ese cobro del banco ya acredito otra orden: el mismo dinero no se cuenta dos veces (R-BIL-10). */
    public boolean yaAcreditoOtra(DSLContext dsl, String referenciaExterna, UUID ordenId) {
        return Datos.comoSistema(
                dsl,
                () -> dsl.fetchExists(DSL.selectOne()
                        .from(DSL.table(DSL.name("nucleo_financiero", "orden_recarga")))
                        .where(DSL.field("referencia_externa", String.class).eq(referenciaExterna))
                        .and(DSL.field("id", UUID.class).ne(ordenId))));
    }

    /** Una orden que acaba de pasar a {@code EXPIRADA}: lo justo para avisar el hecho sin releerla. */
    public record Expirada(UUID id, UUID cuentaId, Dinero bruto) {}

    /**
     * Pasa a {@code EXPIRADA} las ordenes pendientes cuyo plazo ya vencio y devuelve cuales fueron. La precondicion
     * ({@code estado = 'PENDIENTE'}) va en el propio {@code UPDATE}: una orden que otra transaccion acredito en ese
     * instante no coincide, y dos corridas a la vez no expiran (ni avisan) dos veces la misma. La que ya se cobro y espera
     * a Tesoreria no vence: seria decirle «vencio» a quien pago.
     */
    public List<Expirada> expirarVencidas(DSLContext dsl, OffsetDateTime ahora) {
        return dsl.update(DSL.table(DSL.name("nucleo_financiero", "orden_recarga")))
                .set(DSL.field("estado", String.class), "EXPIRADA")
                .where(DSL.field("estado").eq("PENDIENTE"))
                .and(DSL.field("expira_en", OffsetDateTime.class).lt(ahora))
                .and("NOT EXISTS (SELECT 1 FROM nucleo_financiero.recarga_sin_acreditar s"
                        + " WHERE s.orden_recarga_id = orden_recarga.id AND s.estado = 'PENDIENTE')")
                .returning(
                        DSL.field("id", UUID.class),
                        DSL.field("cuenta_billetera_id", UUID.class),
                        DSL.field("monto_bruto", java.math.BigDecimal.class),
                        DSL.field("moneda", String.class))
                .fetch()
                .map(r -> new Expirada(
                        r.get(0, UUID.class),
                        r.get(1, UUID.class),
                        Dinero.de(
                                r.get(2, java.math.BigDecimal.class),
                                Moneda.valueOf(r.get(3, String.class).trim()))));
    }

    /**
     * Guarda el QR del proveedor, <b>solo la primera vez</b>. El {@code qr_contenido IS NULL} en el
     * {@code WHERE} hace que un reintento (misma clave, mismo pedido) no pise el QR que la persona ya
     * pudo haber escaneado: se queda el primero.
     */
    public void guardarQr(DSLContext dsl, UUID ordenId, CobroQr cobro) {
        dsl.update(DSL.table(DSL.name("nucleo_financiero", "orden_recarga")))
                .set(DSL.field("qr_contenido", String.class), cobro.contenido())
                .set(DSL.field("qr_origen", String.class), cobro.origen())
                .where(DSL.field("id", UUID.class).eq(ordenId))
                .and(DSL.field("qr_contenido").isNull())
                .execute();
    }

    /** El QR guardado de la orden, si el proveedor emitio uno. */
    public Optional<CobroQr> cobroQr(DSLContext dsl, UUID ordenId) {
        Record fila = dsl.select(DSL.field("qr_contenido", String.class), DSL.field("qr_origen", String.class))
                .from(DSL.table(DSL.name("nucleo_financiero", "orden_recarga")))
                .where(DSL.field("id", UUID.class).eq(ordenId))
                .and(DSL.field("qr_contenido").isNotNull())
                .fetchOne();
        return Optional.ofNullable(fila)
                .map(f -> new CobroQr(f.get("qr_contenido", String.class), f.get("qr_origen", String.class)));
    }

    /** El instrumento de fondeo, si esta verificado y es del titular. */
    public Optional<Instrumento> instrumento(DSLContext dsl, UUID instrumentoId) {
        Record fila = dsl.select(
                        DSL.field("usuario_id", UUID.class),
                        DSL.field("estado_verificacion", String.class),
                        DSL.field("titular_coincide", Boolean.class),
                        DSL.field("bloqueado_hasta", OffsetDateTime.class))
                .from(DSL.table(DSL.name("nucleo_financiero", "instrumento_fondeo")))
                .where(DSL.field("id", UUID.class).eq(instrumentoId))
                .fetchOne();
        return Optional.ofNullable(fila)
                .map(f -> new Instrumento(
                        f.get("usuario_id", UUID.class),
                        "VERIFICADO".equals(f.get("estado_verificacion", String.class)),
                        f.get("titular_coincide", Boolean.class),
                        Optional.ofNullable(f.get("bloqueado_hasta", OffsetDateTime.class))));
    }

    public record Orden(
            UUID id,
            UUID cuentaId,
            Dinero bruto,
            Dinero acreditado,
            String estado,
            OffsetDateTime solicitadaEn,
            OffsetDateTime expiraEn,
            UUID transaccionId,
            String referenciaExterna,
            Optional<UUID> instrumentoId,
            String medio,
            Optional<UUID> cotizacionId) {
        /** Vencida tambien: el plazo es para pagar, no para que el banco nos cuente que se pago. */
        public boolean admitePago() {
            return "PENDIENTE".equals(estado) || "EXPIRADA".equals(estado);
        }
    }

    public record Instrumento(
            UUID usuarioId, boolean verificado, boolean titularCoincide, Optional<OffsetDateTime> bloqueadoHasta) {}
}
