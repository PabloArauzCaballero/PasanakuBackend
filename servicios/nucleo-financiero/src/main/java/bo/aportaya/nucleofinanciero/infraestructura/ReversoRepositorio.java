package bo.aportaya.nucleofinanciero.infraestructura;

import bo.aportaya.nucleofinanciero.dominio.TitularDeBilletera;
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

/** {@code reverso_transaccion} y la lectura de la transaccion que se reversa. */
@Component
public class ReversoRepositorio {

    /** La transaccion original con sus patas, para poder invertirlas exactamente. */
    public Optional<Original> original(DSLContext dsl, UUID transaccionId) {
        Record cabecera = dsl.select(
                        DSL.field("id", UUID.class),
                        DSL.field("tipo", String.class),
                        DSL.field("estado", String.class),
                        DSL.field("moneda", String.class),
                        DSL.field("monto_total", BigDecimal.class),
                        DSL.field("origen_tipo", String.class),
                        DSL.field("origen_id", UUID.class),
                        DSL.field("asiento_contable_id", UUID.class),
                        DSL.field(
                                        "substring(clave_idempotencia FROM '^aporte-cobrado:([0-9a-f-]{36})$')::uuid",
                                        UUID.class)
                                .as("pago_id"))
                .from(DSL.table(DSL.name("nucleo_financiero", "transaccion_billetera")))
                .where(DSL.field("id", UUID.class).eq(transaccionId))
                .fetchOne();
        if (cabecera == null) {
            return Optional.empty();
        }
        Moneda moneda = Moneda.valueOf(cabecera.get("moneda", String.class));

        List<Movimiento> patas = dsl.select(
                        DSL.field("cuenta_billetera_id", UUID.class),
                        DSL.field("sentido", String.class),
                        DSL.field("monto", BigDecimal.class),
                        DSL.field("glosa", String.class))
                .from(DSL.table(DSL.name("nucleo_financiero", "movimiento_billetera")))
                .where(DSL.field("transaccion_id", UUID.class).eq(transaccionId))
                .orderBy(DSL.field("orden").asc())
                .fetch(f -> new Movimiento(
                        f.get("cuenta_billetera_id", UUID.class),
                        f.get("sentido", String.class),
                        Dinero.de(f.get("monto", BigDecimal.class), moneda),
                        f.get("glosa", String.class)));

        return Optional.of(new Original(
                cabecera.get("id", UUID.class),
                cabecera.get("tipo", String.class),
                cabecera.get("estado", String.class),
                Dinero.de(cabecera.get("monto_total", BigDecimal.class), moneda),
                patas,
                cabecera.get("origen_tipo", String.class),
                cabecera.get("origen_id", UUID.class),
                Optional.ofNullable(cabecera.get("asiento_contable_id", UUID.class)),
                Optional.ofNullable(cabecera.get("pago_id", UUID.class))));
    }

    /** La operacion con la que empezo esa cadena de reversos, y si despues de todos ellos sigue en pie. */
    public record OrigenDelReverso(String tipo, boolean esDeCuota, boolean sigueEnPie) {}

    /** De que operacion es ese reverso, aunque sea el reverso de otro (los hay de antes de R-BIL-53). */
    public OrigenDelReverso origenDe(DSLContext dsl, UUID reversoId) {
        // SQL-SEGURO: literal de texto, `?` con bind real, sin entrada interpolada.
        return dsl.fetchSingle(
                        """
                        WITH RECURSIVE cadena AS (
                          SELECT t.tipo, t.origen_tipo, t.origen_id, 0 AS reversos
                            FROM nucleo_financiero.transaccion_billetera t WHERE t.id = ?
                          UNION ALL
                          SELECT t.tipo, t.origen_tipo, t.origen_id, c.reversos + 1
                            FROM cadena c JOIN nucleo_financiero.transaccion_billetera t ON t.id = c.origen_id
                           WHERE c.tipo = 'REVERSO'
                        )
                        SELECT tipo, origen_tipo = 'OBLIGACION_APORTE' AS de_cuota, reversos % 2 = 0 AS en_pie
                          FROM cadena ORDER BY reversos DESC LIMIT 1
                        """,
                        reversoId)
                .map(f -> new OrigenDelReverso(
                        f.get("tipo", String.class), f.get("de_cuota", Boolean.class), f.get("en_pie", Boolean.class)));
    }

    /**
     * R-BIL-46 · de quien son las billeteras que toca una transaccion: una persona, un negocio, o nadie (grupo, plataforma).
     * Una pata cuya billetera no se puede ver sale con {@code visible = false}: quien llama no la toma por ajena.
     */
    public List<TitularDeBilletera> titulares(DSLContext dsl, UUID transaccionId) {
        return dsl.fetch(
                        """
                        SELECT DISTINCT c.id IS NOT NULL AS visible, c.usuario_id, c.socio_comercial_id, c.grupo_id
                          FROM nucleo_financiero.movimiento_billetera m
                          LEFT JOIN nucleo_financiero.cuenta_billetera c ON c.id = m.cuenta_billetera_id
                         WHERE m.transaccion_id = ?""",
                        transaccionId)
                .map(r -> new TitularDeBilletera(
                        r.get("visible", Boolean.class),
                        r.get("usuario_id", UUID.class),
                        r.get("socio_comercial_id", UUID.class),
                        r.get("grupo_id", UUID.class)));
    }

    /**
     * El contra-asiento que ya tiene un asiento, si alguien lo reverso por otro camino (CU-24 directo, un evento
     * {@code *_reversada}). R-AUD-15 garantiza que hay a lo sumo uno.
     */
    public Optional<UUID> contraAsientoDe(DSLContext dsl, UUID asientoId) {
        return dsl.select(DSL.field("id", UUID.class))
                .from(DSL.table(DSL.name("nucleo_financiero", "asiento_contable")))
                .where(DSL.field("asiento_reversa_id", UUID.class).eq(asientoId))
                .fetchOptional(r -> r.value1());
    }

    /**
     * Las lineas de un asiento, normalizadas para comparar (R7-18): cuenta, debe y haber con dos decimales, y moneda.
     * Ordenadas, para que la comparacion no dependa del orden de insercion.
     */
    public List<String> lineasDe(DSLContext dsl, UUID asientoId) {
        return dsl
                .select(
                        DSL.field("cuenta_id", UUID.class),
                        DSL.field("debe", BigDecimal.class),
                        DSL.field("haber", BigDecimal.class),
                        DSL.field("moneda", String.class))
                .from(DSL.table(DSL.name("nucleo_financiero", "movimiento_contable")))
                .where(DSL.field("asiento_id", UUID.class).eq(asientoId))
                .fetch(r -> r.value1() + "|" + r.value2().setScale(2).toPlainString() + "|"
                        + r.value3().setScale(2).toPlainString() + "|"
                        + r.value4().trim())
                .stream()
                .sorted()
                .toList();
    }

    /**
     * El cargo que esa transaccion llevaba: la orden que la origino, con su costo y la cotizacion que lo
     * respaldo. Solo las recargas y los retiros cobran; para cualquier otro origen no hay cargo.
     *
     * <p>Una orden de recarga puede tener mas de un pago sumado (CU-174). El estado y la comision son del que la acredito:
     * reversar otro no los toca.
     */
    public Optional<Cargo> cargoDe(DSLContext dsl, Original original) {
        boolean recarga = "ORDEN_RECARGA".equals(original.origenTipo());
        if (!recarga && !"ORDEN_RETIRO".equals(original.origenTipo())) {
            return Optional.empty();
        }
        String tabla = recarga ? "orden_recarga" : "orden_retiro";
        String columnaCosto = recarga ? "costo_proveedor" : "costo_retiro";
        Record fila = dsl.select(
                        DSL.field(columnaCosto, BigDecimal.class).as("costo"),
                        DSL.field("moneda", String.class),
                        DSL.field("cotizacion_id", UUID.class))
                .from(DSL.table(DSL.name("nucleo_financiero", tabla)))
                .where(DSL.field("id", UUID.class).eq(original.origenId()))
                .and(recarga ? DSL.field("transaccion_id", UUID.class).eq(original.id()) : DSL.noCondition())
                .fetchOne();
        if (fila == null) {
            return Optional.empty();
        }
        return Optional.of(new Cargo(
                original.origenTipo(),
                original.origenId(),
                Dinero.de(fila.get("costo", BigDecimal.class), Moneda.valueOf(fila.get("moneda", String.class))),
                Optional.ofNullable(fila.get("cotizacion_id", UUID.class))));
    }

    /**
     * El retiro reversado deja de figurar como pagado. El control de encaje no lo frena: desde F1.L4.M22 solo mira el alta
     * y el paso a AUTORIZADA (R-BIL-11b).
     */
    public void marcarRetiroReversado(DSLContext dsl, UUID ordenId) {
        dsl.update(DSL.table(DSL.name("nucleo_financiero", "orden_retiro")))
                .set(DSL.field("estado", String.class), "REVERSADA")
                .where(DSL.field("id", UUID.class).eq(ordenId))
                .and(DSL.field("estado").eq("PAGADA"))
                .execute();
    }

    /** La recarga reversada deja de figurar como acreditada. */
    public void marcarRecargaReversada(DSLContext dsl, UUID ordenId) {
        dsl.update(DSL.table(DSL.name("nucleo_financiero", "orden_recarga")))
                .set(DSL.field("estado", String.class), "REVERSADA")
                .where(DSL.field("id", UUID.class).eq(ordenId))
                .and(DSL.field("estado").eq("ACREDITADA"))
                .execute();
    }

    /**
     * ¿Ya se reverso? R-BIL-15 lo garantiza con un unico parcial, pero preguntarlo
     * antes permite devolver el codigo del contrato en vez de una violacion cruda.
     */
    public boolean yaFueReversada(DSLContext dsl, UUID transaccionOriginalId) {
        return dsl.fetchCount(
                        DSL.table(DSL.name("nucleo_financiero", "reverso_transaccion")),
                        DSL.field("transaccion_original_id", UUID.class).eq(transaccionOriginalId),
                        DSL.field("estado").ne("RECHAZADO"))
                > 0;
    }

    /**
     * ¿Reversar esto pagaria dos veces el mismo capital? Pasa al reversar una inversion ya rescatada: el rescate devolvio la
     * plata y el reverso la devolveria otra vez, desde el capital de otra persona (R-BIL-39). La base lo garantiza; se pregunta
     * antes, con las cuentas ya bloqueadas, para devolver el codigo del contrato. Lectura de sistema: la custodia no es de nadie.
     */
    public boolean pasariaElCapitalInvertido(DSLContext dsl, UUID transaccionOriginalId) {
        return Datos.comoSistema(dsl, () -> dsl.fetchOptional(
                        """
                        SELECT nucleo_financiero.fn_bil_capital_en_custodia(o.orden, t.moneda::text)
                               + (SELECT COALESCE(SUM(CASE WHEN m.sentido = 'CREDITO' THEN -m.monto ELSE m.monto END), 0)
                                    FROM nucleo_financiero.movimiento_billetera m
                                    JOIN nucleo_financiero.cuenta_billetera c ON c.id = m.cuenta_billetera_id
                                   WHERE m.transaccion_id = t.id AND c.tipo = 'CUSTODIA_INVERSION') < 0 AS pasaria
                          FROM nucleo_financiero.transaccion_billetera t
                          CROSS JOIN LATERAL (SELECT nucleo_financiero.fn_bil_orden_de_inversion(t.id) AS orden) o
                         WHERE t.id = ? AND o.orden IS NOT NULL
                        """,
                        transaccionOriginalId)
                .map(f -> f.get("pasaria", Boolean.class))
                .orElse(false));
    }

    /** ¿La plata salio de la billetera de un fondo de garantia? Lectura de sistema: esa billetera no es de una persona. */
    public boolean salioDelFondo(DSLContext dsl, UUID transaccionId) {
        return Datos.comoSistema(dsl, () -> dsl.fetchOne(
                        """
                        SELECT EXISTS (SELECT 1 FROM nucleo_financiero.movimiento_billetera m
                                         JOIN nucleo_financiero.cuenta_billetera c ON c.id = m.cuenta_billetera_id
                                        WHERE m.transaccion_id = ? AND m.sentido = 'DEBITO'
                                          AND c.tipo IN ('FONDO_GRUPO', 'FONDO_GARANTIA')) AS salio
                        """,
                        transaccionId)
                .get("salio", Boolean.class));
    }

    public UUID registrar(
            DSLContext dsl,
            UUID originalId,
            UUID transaccionReversoId,
            UUID autorizadaPor,
            String tipo,
            String motivo,
            Dinero monto,
            OffsetDateTime ahora) {

        UUID id = UUID.randomUUID();
        dsl.insertInto(DSL.table(DSL.name("nucleo_financiero", "reverso_transaccion")))
                .set(DSL.field("id", UUID.class), id)
                .set(DSL.field("transaccion_original_id", UUID.class), originalId)
                .set(DSL.field("transaccion_reverso_id", UUID.class), transaccionReversoId)
                .set(DSL.field("autorizada_por", UUID.class), autorizadaPor)
                .set(DSL.field("tipo", String.class), tipo)
                .set(DSL.field("motivo", String.class), motivo)
                .set(DSL.field("monto_reversado", BigDecimal.class), monto.monto())
                .set(DSL.field("estado", String.class), "EJECUTADO")
                .set(DSL.field("solicitada_en", OffsetDateTime.class), ahora)
                .set(DSL.field("ejecutada_en", OffsetDateTime.class), ahora)
                .execute();
        return id;
    }

    /*
     * No hay `marcarOriginalReversada`, y no es un olvido.
     *
     * `transaccion_billetera` es append-only y R-AUD-01 rechaza cualquier UPDATE,
     * tambien sobre la cabecera. Esta bien que sea asi: la transaccion original es un
     * hecho que ocurrio, y cambiarle el estado seria reescribir el pasado. El vinculo
     * entre lo que paso y su correccion lo lleva `reverso_transaccion`, que es donde
     * corresponde, y de ahi sale la respuesta a «¿esto ya se reverso?».
     */

    public record Cargo(String ordenTipo, UUID ordenId, Dinero costo, Optional<UUID> cotizacionId) {}

    public record Original(
            UUID id,
            String tipo,
            String estado,
            Dinero montoTotal,
            List<Movimiento> patas,
            String origenTipo,
            UUID origenId,
            // B-47: el asiento del mayor que la transaccion lleva enlazado, si lo tiene. Su reverso deja el
            // contra-asiento.
            Optional<UUID> asientoId,
            // El pago de aportes que ese movimiento debito, si era el aporte de una cuota.
            Optional<UUID> pagoId) {

        /** Solo se reversa lo aplicado: lo rechazado o ya reversado no tiene efecto que deshacer. */
        public boolean esReversable() {
            return "APLICADA".equals(estado);
        }

        /** La devolucion que hace CU-19 (la del fondo al cerrar el grupo tiene otro origen). */
        public boolean esReembolsoDeUnAporte() {
            return "DEVOLUCION".equals(tipo) && "OBLIGACION_APORTE".equals(origenTipo);
        }
    }

    public record Movimiento(UUID cuentaId, String sentido, Dinero monto, String glosa) {

        /** El sentido opuesto: reversar es escribir el espejo, no borrar el original. */
        public String sentidoInverso() {
            return "DEBITO".equals(sentido) ? "CREDITO" : "DEBITO";
        }
    }
}
