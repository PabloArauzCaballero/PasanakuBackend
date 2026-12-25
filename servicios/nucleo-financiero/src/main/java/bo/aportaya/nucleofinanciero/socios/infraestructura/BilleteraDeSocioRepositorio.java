package bo.aportaya.nucleofinanciero.socios.infraestructura;

import bo.aportaya.nucleofinanciero.socios.dominio.MovimientoDeSocio;
import bo.aportaya.nucleofinanciero.socios.dominio.RetiroDelSocio;
import bo.aportaya.plataforma.datos.Datos;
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
 * Las lecturas del libro que arman la billetera del socio. Todas con el rol de sistema: la cuenta {@code SOCIO_COMERCIAL}
 * no es de una persona y las retenciones {@code COMPRA_A_ALIADO} estan en billeteras de compradores; a estas consultas
 * solo se llega despues de que publicidad confirmo que quien pide representa al socio ({@link AccesoDeSocio}), y cada
 * una filtra por el socio o por SU cuenta. Ninguna devuelve datos de los compradores: solo sumas e identificadores.
 */
@Component
public class BilleteraDeSocioRepositorio {

    private static final String ESQUEMA = "nucleo_financiero";

    /** Σ retenciones vigentes COMPRA_A_ALIADO del socio: lo vendido que todavia no se le acredito. */
    public Dinero porLiberar(DSLContext dsl, UUID socioId, Moneda moneda) {
        return Datos.comoSistema(dsl, () -> {
            BigDecimal suma = dsl.select(DSL.coalesce(DSL.sum(DSL.field("r.monto", BigDecimal.class)), BigDecimal.ZERO))
                    .from(DSL.table(DSL.name(ESQUEMA, "retencion_saldo")).as("r"))
                    .join(DSL.table(DSL.name(ESQUEMA, "cuenta_billetera")).as("c"))
                    .on(DSL.field("c.id", UUID.class).eq(DSL.field("r.cuenta_billetera_id", UUID.class)))
                    .where(DSL.field("r.socio_comercial_id", UUID.class).eq(socioId))
                    .and(DSL.field("r.motivo", String.class).eq("COMPRA_A_ALIADO"))
                    .and(DSL.field("r.estado", String.class).eq("VIGENTE"))
                    .and(DSL.field("c.moneda", String.class).eq(moneda.name()))
                    .fetchOne(0, BigDecimal.class);
            return Dinero.de(suma, moneda);
        });
    }

    /** Σ retenciones vigentes de la cuenta del socio que son de una orden de retiro (CU-11 las rotula ORDEN_RETIRO). */
    public Dinero enRetiro(DSLContext dsl, UUID cuentaId, Moneda moneda) {
        return Datos.comoSistema(
                dsl,
                () -> Dinero.de(
                        dsl.select(DSL.coalesce(DSL.sum(DSL.field("monto", BigDecimal.class)), BigDecimal.ZERO))
                                .from(DSL.table(DSL.name(ESQUEMA, "retencion_saldo")))
                                .where(DSL.field("cuenta_billetera_id", UUID.class)
                                        .eq(cuentaId))
                                .and(DSL.field("estado", String.class).eq("VIGENTE"))
                                .and(DSL.field("referencia_tipo", String.class).eq("ORDEN_RETIRO"))
                                .fetchOne(0, BigDecimal.class),
                        moneda));
    }

    /** Σ creditos − Σ debitos de la cuenta (sin las retenciones). */
    public Dinero movimientos(DSLContext dsl, UUID cuentaId, Moneda moneda) {
        return Datos.comoSistema(dsl, () -> {
            var signado = DSL.when(
                            DSL.field("sentido", String.class).eq("CREDITO"), DSL.field("monto", BigDecimal.class))
                    .otherwise(DSL.field("monto", BigDecimal.class).neg());
            return Dinero.de(
                    dsl.select(DSL.coalesce(DSL.sum(signado), BigDecimal.ZERO))
                            .from(DSL.table(DSL.name(ESQUEMA, "movimiento_billetera")))
                            .where(DSL.field("cuenta_billetera_id", UUID.class).eq(cuentaId))
                            .fetchOne(0, BigDecimal.class),
                    moneda);
        });
    }

    /** Σ retenciones vigentes de la cuenta, de cualquier motivo. */
    public Dinero retenido(DSLContext dsl, UUID cuentaId, Moneda moneda) {
        return Datos.comoSistema(
                dsl,
                () -> Dinero.de(
                        dsl.select(DSL.coalesce(DSL.sum(DSL.field("monto", BigDecimal.class)), BigDecimal.ZERO))
                                .from(DSL.table(DSL.name(ESQUEMA, "retencion_saldo")))
                                .where(DSL.field("cuenta_billetera_id", UUID.class)
                                        .eq(cuentaId))
                                .and(DSL.field("estado", String.class).eq("VIGENTE"))
                                .fetchOne(0, BigDecimal.class),
                        moneda));
    }

    /**
     * Una pagina de movimientos de la cuenta del socio, del mas nuevo al mas viejo con desempate por id (orden
     * determinista, regla 96.6.2), despues del cursor si viene. Pide {@code limite + 1} para saber si hay otra pagina.
     */
    public List<MovimientoDeSocio> movimientosDe(
            DSLContext dsl,
            UUID cuentaId,
            Optional<OffsetDateTime> desde,
            Optional<OffsetDateTime> hasta,
            Optional<MovimientoDeSocio.Cursor> despuesDe,
            int limite) {
        return Datos.comoSistema(dsl, () -> {
            var registrado = DSL.field("m.registrado_en", OffsetDateTime.class);
            var id = DSL.field("m.id", UUID.class);
            var condicion = DSL.field("m.cuenta_billetera_id", UUID.class).eq(cuentaId);
            if (desde.isPresent()) {
                condicion = condicion.and(registrado.ge(desde.get()));
            }
            if (hasta.isPresent()) {
                condicion = condicion.and(registrado.lt(hasta.get()));
            }
            if (despuesDe.isPresent()) {
                condicion = condicion.and(DSL.row(registrado, id)
                        .lt(DSL.row(
                                DSL.val(despuesDe.get().registradoEn()),
                                DSL.val(despuesDe.get().id()))));
            }
            var sentido = DSL.field("m.sentido", String.class);
            var monto = DSL.field("m.monto", BigDecimal.class);
            var posterior = DSL.field("m.saldo_disponible_posterior", BigDecimal.class);
            var tipo = DSL.field("t.tipo", String.class);
            var origen = DSL.field("t.origen_id", UUID.class);
            var compra = DSL.field("r.referencia_id", UUID.class);
            return dsl.select(id, sentido, monto, posterior, registrado, tipo, origen, compra)
                    .from(DSL.table(DSL.name(ESQUEMA, "movimiento_billetera")).as("m"))
                    .join(DSL.table(DSL.name(ESQUEMA, "transaccion_billetera")).as("t"))
                    .on(DSL.field("t.id", UUID.class).eq(DSL.field("m.transaccion_id", UUID.class)))
                    .leftJoin(DSL.table(DSL.name(ESQUEMA, "retencion_saldo")).as("r"))
                    .on(DSL.field("t.tipo", String.class)
                            .eq("COMPRA_A_ALIADO")
                            .and(DSL.field("r.id", UUID.class).eq(DSL.field("t.origen_id", UUID.class))))
                    .where(condicion)
                    .orderBy(registrado.desc(), id.desc())
                    .limit(limite + 1)
                    .fetch(f -> new MovimientoDeSocio(
                            f.get(id),
                            f.get(sentido),
                            f.get(monto),
                            f.get(posterior),
                            f.get(registrado),
                            f.get(tipo),
                            f.get(origen),
                            Optional.ofNullable(f.get(compra))));
        });
    }

    /** La orden que el socio pidio con esa clave, desde cualquiera de sus billeteras, tambien una cerrada. */
    public Optional<UUID> retiroConClave(DSLContext dsl, UUID socioId, String clave) {
        return Datos.comoSistema(
                dsl,
                () -> dsl.fetchOptional(
                                """
                                SELECT o.id FROM nucleo_financiero.orden_retiro o
                                  JOIN nucleo_financiero.cuenta_billetera c ON c.id = o.cuenta_billetera_id
                                 WHERE c.socio_comercial_id = ? AND o.clave_idempotencia = ?
                                 ORDER BY o.solicitada_en, o.id LIMIT 1
                                """,
                                socioId,
                                clave)
                        .map(f -> f.get(0, UUID.class)));
    }

    /**
     * Las ordenes de retiro de la cuenta del socio, de la mas nueva a la mas vieja con desempate por id, despues del
     * cursor si viene; {@code limite + 1} filas para saber si hay otra pagina. El destino, solo enmascarado.
     */
    public List<RetiroDelSocio> retirosDe(
            DSLContext dsl, UUID cuentaId, Optional<MovimientoDeSocio.Cursor> despuesDe, int limite) {
        return Datos.comoSistema(dsl, () -> {
            var solicitada = DSL.field("o.solicitada_en", OffsetDateTime.class);
            var id = DSL.field("o.id", UUID.class);
            var estado = DSL.field("o.estado", String.class);
            var monto = DSL.field("o.monto_solicitado", BigDecimal.class);
            var costo = DSL.field("o.costo_retiro", BigDecimal.class);
            var neto = DSL.field("o.monto_neto", BigDecimal.class);
            var moneda = DSL.field("o.moneda", String.class);
            var enmascarado = DSL.field("i.enmascarado", String.class);
            var pagada = DSL.field("o.pagada_en", OffsetDateTime.class);
            var condicion = DSL.field("o.cuenta_billetera_id", UUID.class).eq(cuentaId);
            if (despuesDe.isPresent()) {
                condicion = condicion.and(DSL.row(solicitada, id)
                        .lt(DSL.row(
                                DSL.val(despuesDe.get().registradoEn()),
                                DSL.val(despuesDe.get().id()))));
            }
            return dsl.select(id, estado, monto, costo, neto, moneda, enmascarado, solicitada, pagada)
                    .from(DSL.table(DSL.name(ESQUEMA, "orden_retiro")).as("o"))
                    .leftJoin(DSL.table(DSL.name(ESQUEMA, "instrumento_fondeo")).as("i"))
                    .on(DSL.field("i.id", UUID.class).eq(DSL.field("o.instrumento_destino_id", UUID.class)))
                    .where(condicion)
                    .orderBy(solicitada.desc(), id.desc())
                    .limit(limite + 1)
                    .fetch(f -> new RetiroDelSocio(
                            f.get(id),
                            f.get(estado),
                            f.get(monto),
                            f.get(costo),
                            f.get(neto),
                            f.get(moneda).strip(),
                            Optional.ofNullable(f.get(enmascarado)),
                            f.get(solicitada),
                            Optional.ofNullable(f.get(pagada))));
        });
    }
}
