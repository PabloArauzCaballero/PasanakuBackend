package bo.aportaya.erp.infraestructura;

import bo.aportaya.erp.dominio.HechoContable;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.exception.DataAccessException;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/**
 * {@code cuenta_por_cobrar} y {@code cobro_cuenta_por_cobrar}.
 *
 * <p>**No se cobra por encima del saldo** (R-CTB-06). Cobrar de mas no es un error
 * contable menor: es plata que el cliente reclama y que ya no figura como deuda de la
 * empresa, asi que nadie la ve hasta que llama.
 */
@Component
public class CobranzasRepositorio {

    /** Vacio si esa factura ya tiene su cuenta: lo decide el indice unico (R-CTB-30), no una lectura previa. */
    public Optional<UUID> abrir(
            DSLContext dsl,
            String origenTipo,
            UUID origenId,
            UUID terceroId,
            BigDecimal monto,
            String moneda,
            java.time.LocalDate vencimiento,
            UUID abiertaPor) {

        UUID id = UUID.randomUUID();
        var alta = dsl.insertInto(DSL.table(DSL.name("erp", "cuenta_por_cobrar")))
                .set(DSL.field("id", UUID.class), id)
                .set(DSL.field("origen_tipo", String.class), origenTipo)
                .set(DSL.field("origen_id", UUID.class), origenId)
                .set(DSL.field("tercero_comercial_id", UUID.class), terceroId)
                .set(DSL.field("monto", BigDecimal.class), monto)
                .set(DSL.field("moneda", String.class), moneda)
                .set(DSL.field("monto_cobrado", BigDecimal.class), BigDecimal.ZERO)
                .set(DSL.field("fecha_vencimiento", java.time.LocalDate.class), vencimiento)
                .set(DSL.field("estado", String.class), "PENDIENTE")
                .set(DSL.field("abierta_por", UUID.class), abiertaPor)
                .set(DSL.field("abierta_en", java.time.OffsetDateTime.class), DSL.currentOffsetDateTime())
                .onConflictDoNothing();
        try {
            return alta.execute() == 0 ? Optional.empty() : Optional.of(id);
        } catch (DataAccessException rechazo) {
            // Lo compara la base: la factura vive en publicidad, que este servicio no lee.
            if (String.valueOf(rechazo.getMessage()).contains("R-PUB-52")) {
                throw new ErrorDeNegocio(
                        CodigoError.de(104, 8),
                        "La cuenta no coincide con la factura de publicidad: revisa la factura, el importe y la moneda.");
            }
            throw rechazo;
        }
    }

    /** Lo que se cobra por ese origen, si ya tiene cuenta. */
    public Optional<Importe> importeDelOrigen(DSLContext dsl, String origenTipo, UUID origenId) {
        return dsl.select(
                        DSL.field("id", UUID.class),
                        DSL.field("monto", BigDecimal.class),
                        DSL.field("moneda", String.class))
                .from(DSL.table(DSL.name("erp", "cuenta_por_cobrar")))
                .where(DSL.field("origen_tipo", String.class).eq(origenTipo))
                .and(DSL.field("origen_id", UUID.class).eq(origenId))
                .fetchOptional(f -> new Importe(
                        f.get("id", UUID.class), f.get("monto", BigDecimal.class), f.get("moneda", String.class)));
    }

    public record Importe(UUID cuentaId, BigDecimal monto, String moneda) {}

    /**
     * La cuenta con bloqueo y **lo cobrado derivado de sus cobros**.
     *
     * <p>{@code cuenta_por_cobrar} es append-only (R-AUD-01), asi que
     * {@code monto_cobrado} se queda en cero para siempre. Lo cobrado es la suma de
     * {@code cobro_cuenta_por_cobrar}, que es donde esta el hecho.
     *
     * <p>El saldo se decide leyendo esa suma: sin bloquear, dos cobros simultaneos leen el mismo total y los dos
     * pasan. El candado es consultivo por cuenta y no {@code FOR UPDATE}, porque PostgreSQL exige UPDATE para
     * bloquear la fila y {@code svc_erp} no lo tiene sobre una tabla append-only: respondia 42501 (ADR-093). La
     * lectura va DESPUES del candado, asi que ve lo que dejo el cobro anterior.
     */
    public Optional<UUID> cuentaDelCobro(DSLContext dsl, UUID cobroId) {
        return dsl.fetchOptional("SELECT cuenta_por_cobrar_id FROM erp.cobro_cuenta_por_cobrar WHERE id = ?", cobroId)
                .map(f -> f.get(0, UUID.class));
    }

    /** Con la anulacion ya CONFIRMADA; una pedida y sin responder no cuenta. */
    public boolean anulada(DSLContext dsl, UUID cuentaId) {
        return dsl.fetchOne("SELECT erp.fn_ctb_anulado('CUENTA_POR_COBRAR', ?)", cuentaId)
                .get(0, Boolean.class);
    }

    public Optional<Cuenta> bloqueada(DSLContext dsl, UUID id) {
        dsl.execute("SELECT pg_advisory_xact_lock(hashtextextended(?, 0::bigint))", "cuenta_por_cobrar|" + id);
        var cuenta = dsl.select(
                        DSL.field("id", UUID.class),
                        DSL.field("monto", BigDecimal.class),
                        DSL.field("moneda", String.class),
                        DSL.field("estado", String.class),
                        DSL.field("origen_tipo", String.class),
                        DSL.field("origen_id", UUID.class),
                        DSL.field(
                                        "erp.fn_ctb_anulado('CUENTA_POR_COBRAR', id) OR erp.fn_ctb_anulacion_pendiente('CUENTA_POR_COBRAR', id)",
                                        Boolean.class)
                                .as("con_anulacion"),
                        DSL.field("erp.fn_ctb_por_corregir(id)", Boolean.class).as("por_corregir"),
                        DSL.field("erp.fn_ctb_autor('CUENTA_POR_COBRAR', id)", UUID.class)
                                .as("autor"))
                .from(DSL.table(DSL.name("erp", "cuenta_por_cobrar")))
                .where(DSL.field("id", UUID.class).eq(id))
                .fetchOne();
        if (cuenta == null) {
            return Optional.empty();
        }
        // La misma suma con que la base frena un cobro de mas (R-CTB-06); lo acreditado por notas no es plata que
        // entro.
        var saldado =
                dsl.fetchOne("SELECT erp.fn_ctb_saldado('CUENTA_POR_COBRAR', ?), erp.fn_ctb_acreditado(?)", id, id);
        BigDecimal acreditado = saldado.get(1, BigDecimal.class);

        return Optional.of(new Cuenta(
                cuenta.get("id", UUID.class),
                cuenta.get("monto", BigDecimal.class),
                saldado.get(0, BigDecimal.class).subtract(acreditado),
                acreditado,
                cuenta.get("moneda", String.class),
                cuenta.get("estado", String.class),
                cuenta.get("con_anulacion", Boolean.class),
                cuenta.get("por_corregir", Boolean.class),
                cuenta.get("autor", UUID.class),
                new HechoContable.Procedencia(
                        cuenta.get("origen_tipo", String.class), cuenta.get("origen_id", UUID.class))));
    }

    /** El cobro que ya se registro con esa clave en esa cuenta (R-CTB-54), con lo cobrado hasta el inclusive. */
    public Optional<Cobro> cobroPorClave(DSLContext dsl, UUID cuentaId, UUID clave) {
        return Optional.ofNullable(dsl.fetchOne(
                        """
                SELECT k.id, k.monto, k.forma_cobro, k.registrado_por, erp.fn_ctb_anulado('COBRO', k.id) AS anulado,
                       (SELECT sum(o.monto) FROM erp.cobro_cuenta_por_cobrar o
                         WHERE o.cuenta_por_cobrar_id = k.cuenta_por_cobrar_id AND o.fecha_cobro <= k.fecha_cobro
                           AND NOT erp.fn_ctb_anulado('COBRO', o.id)) AS hasta
                  FROM erp.cobro_cuenta_por_cobrar k
                 WHERE k.cuenta_por_cobrar_id = ? AND k.clave_idempotencia = ?
                """,
                        cuentaId,
                        clave))
                .map(f -> new Cobro(
                        f.get("id", UUID.class),
                        f.get("monto", BigDecimal.class),
                        f.get("forma_cobro", String.class),
                        f.get("registrado_por", UUID.class),
                        f.get("hasta", BigDecimal.class),
                        f.get("anulado", Boolean.class)));
    }

    public record Cobro(
            UUID id,
            BigDecimal monto,
            String formaCobro,
            UUID registradoPor,
            BigDecimal cobradoHasta,
            boolean anulado) {}

    public UUID cobrar(
            DSLContext dsl,
            UUID cuentaId,
            BigDecimal monto,
            String moneda,
            String formaCobro,
            BigDecimal cobradoNuevo,
            BigDecimal montoTotal,
            OffsetDateTime ahora,
            UUID registradoPor,
            UUID claveIdempotencia) {

        UUID id = UUID.randomUUID();
        dsl.insertInto(DSL.table(DSL.name("erp", "cobro_cuenta_por_cobrar")))
                .set(DSL.field("id", UUID.class), id)
                .set(DSL.field("cuenta_por_cobrar_id", UUID.class), cuentaId)
                .set(DSL.field("monto", BigDecimal.class), monto)
                .set(DSL.field("moneda", String.class), moneda)
                .set(DSL.field("fecha_cobro", OffsetDateTime.class), ahora)
                .set(DSL.field("forma_cobro", String.class), formaCobro)
                .set(DSL.field("registrado_por", UUID.class), registradoPor)
                .set(DSL.field("clave_idempotencia", UUID.class), claveIdempotencia)
                .execute();

        // La cuenta NO se toca: es append-only. Su estado se deriva de la suma de sus
        // cobros, que es la unica cifra que se mueve de verdad.
        return id;
    }

    public record Cuenta(
            UUID id,
            BigDecimal monto,
            BigDecimal montoCobrado,
            BigDecimal acreditado,
            String moneda,
            String estado,
            boolean conAnulacion,
            boolean porCorregir,
            UUID autor,
            HechoContable.Procedencia procedencia) {

        /** Lo que falta cobrar si lo cobrado fuera {@code cobrado}. */
        public BigDecimal saldoCon(BigDecimal cobrado) {
            return monto.subtract(acreditado).subtract(cobrado);
        }
    }
}
