package bo.aportaya.nucleofinanciero.infraestructura;

import bo.aportaya.nucleofinanciero.dominio.Extracto.Asentado;
import bo.aportaya.nucleofinanciero.dominio.SaldoAlCerrar;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * Lo que el extracto lee del libro (CU-15). Se lee como sistema: quien llama ya comprobo que la cuenta es de quien pregunta, y
 * el origen de una recarga vive en una tabla que la persona no ve entera.
 */
@Component
public class ExtractoDelLibroRepositorio {

    /** Una recarga que el proveedor de prueba dio por pagada: el QR guarda ese origen. */
    private static final String ORIGEN_DE_PRUEBA = "PRUEBA";

    /** Lo que tarda en correr el cierre: un movimiento de ese rato pudo entrar en la foto o quedar afuera. */
    private static final int MINUTOS_DEL_CIERRE = 5;

    public Dinero saldoAntesDe(DSLContext dsl, UUID cuentaId, OffsetDateTime inicio, Moneda moneda) {
        return Datos.comoSistema(
                dsl,
                () -> Dinero.de(
                        dsl.fetchOne(
                                        """
                                        SELECT COALESCE(SUM(CASE WHEN sentido = 'CREDITO' THEN monto ELSE -monto END), 0)
                                          FROM nucleo_financiero.movimiento_billetera
                                         WHERE cuenta_billetera_id = ? AND registrado_en < CAST(? AS timestamptz)
                                        """,
                                        cuentaId,
                                        inicio)
                                .get(0, BigDecimal.class),
                        moneda));
    }

    /** Los del periodo, del mas viejo al mas nuevo; {@code fin} no entra. */
    public List<Asentado> entre(
            DSLContext dsl, UUID cuentaId, OffsetDateTime inicio, OffsetDateTime fin, Moneda moneda, int tope) {
        return Datos.comoSistema(dsl, () -> dsl.fetch(
                        """
                                SELECT m.transaccion_id, t.tipo, m.sentido, m.monto, m.glosa, m.registrado_en,
                                       COALESCE(r.qr_origen = ?, FALSE) AS simulado
                                  FROM nucleo_financiero.movimiento_billetera m
                                  JOIN nucleo_financiero.transaccion_billetera t ON t.id = m.transaccion_id
                                  -- El reverso de una recarga de prueba tambien es de prueba.
                                  LEFT JOIN nucleo_financiero.transaccion_billetera o
                                    ON t.tipo = 'REVERSO' AND o.id = t.origen_id
                                  LEFT JOIN nucleo_financiero.orden_recarga r
                                    ON COALESCE(o.origen_tipo, t.origen_tipo) = 'ORDEN_RECARGA'
                                   AND r.id = COALESCE(o.origen_id, t.origen_id)
                                 WHERE m.cuenta_billetera_id = ? AND m.registrado_en >= CAST(? AS timestamptz)
                                   AND m.registrado_en < CAST(? AS timestamptz)
                                 ORDER BY m.registrado_en, t.secuencia, m.orden, m.id
                                 LIMIT ?
                                """,
                        ORIGEN_DE_PRUEBA,
                        cuentaId,
                        inicio,
                        fin,
                        tope)
                .map(f -> new Asentado(
                        f.get("transaccion_id", UUID.class),
                        f.get("tipo", String.class),
                        "CREDITO".equals(f.get("sentido", String.class)),
                        Dinero.de(f.get("monto", BigDecimal.class), moneda),
                        f.get("glosa", String.class),
                        f.get("simulado", Boolean.class),
                        f.get("registrado_en", OffsetDateTime.class))));
    }

    /** La cuenta como la ve la app: lo guardado en su fila, no lo que da sumar el libro. */
    public Cuenta cuenta(DSLContext dsl, UUID cuentaId, Moneda moneda) {
        return Datos.comoSistema(dsl, () -> dsl.fetchOne(
                        """
                                SELECT numero_cuenta, saldo_disponible, saldo_retenido
                                  FROM nucleo_financiero.cuenta_billetera WHERE id = ?
                                """,
                        cuentaId)
                .map(f -> new Cuenta(
                        f.get(0, String.class),
                        Dinero.de(f.get(1, BigDecimal.class), moneda),
                        Dinero.de(f.get(2, BigDecimal.class), moneda))));
    }

    /**
     * Lo que dice el cierre sellado de ese dia, si contradice al libro. Sin cierre no hay contra que comparar.
     *
     * <p>El cierre guarda el saldo del fin de ese dia. Los de antes del 2026-12-25 guardaban el del momento en que corrian
     * (condicion 238) y no se pueden corregir, porque estan sellados: se aceptan si el libro de ese momento los explica
     * ({@link SaldoAlCerrar}).
     */
    public Optional<Dinero> cierreQueContradice(DSLContext dsl, UUID cuentaId, LocalDate fecha, Moneda moneda) {
        return Datos.comoSistema(dsl, () -> dsl.fetchOptional(
                                """
                                SELECT saldo_disponible + saldo_retenido, cerrado_en
                                  FROM nucleo_financiero.saldo_diario_billetera
                                 WHERE cuenta_billetera_id = ? AND fecha = CAST(? AS date)
                                """,
                                cuentaId,
                                fecha)
                        .filter(c -> c.get(0, BigDecimal.class)
                                        .compareTo(saldoAntesDe(
                                                        dsl,
                                                        cuentaId,
                                                        fecha.plusDays(1)
                                                                .atStartOfDay(Reloj.ZONA)
                                                                .toOffsetDateTime(),
                                                        moneda)
                                                .monto())
                                != 0)
                        .filter(c -> !SaldoAlCerrar.explica(
                                c.get(0, BigDecimal.class),
                                saldoAntesDe(
                                                dsl,
                                                cuentaId,
                                                c.get(1, OffsetDateTime.class).minusMinutes(MINUTOS_DEL_CIERRE),
                                                moneda)
                                        .monto(),
                                netosAlrededorDe(dsl, cuentaId, c.get(1, OffsetDateTime.class)))))
                .map(c -> Dinero.de(c.get(0, BigDecimal.class), moneda));
    }

    /** Lo que cada operacion sumo o resto a la cuenta mientras corria el cierre, en orden. */
    private static List<BigDecimal> netosAlrededorDe(DSLContext dsl, UUID cuentaId, OffsetDateTime cierre) {
        return dsl.fetch(
                        """
                        SELECT SUM(CASE WHEN m.sentido = 'CREDITO' THEN m.monto ELSE -m.monto END)
                          FROM nucleo_financiero.movimiento_billetera m
                          JOIN nucleo_financiero.transaccion_billetera t ON t.id = m.transaccion_id
                         WHERE m.cuenta_billetera_id = ?
                           AND m.registrado_en BETWEEN CAST(? AS timestamptz) AND CAST(? AS timestamptz)
                         GROUP BY m.transaccion_id, t.secuencia
                         ORDER BY MIN(m.registrado_en), t.secuencia
                        """,
                        cuentaId,
                        cierre.minusMinutes(MINUTOS_DEL_CIERRE),
                        cierre.plusMinutes(MINUTOS_DEL_CIERRE))
                .map(f -> f.get(0, BigDecimal.class));
    }

    /**
     * El dia de La Paz en que se abrio la billetera. Si el libro tiene algo de antes (una cuenta migrada), manda ese dia:
     * decir una apertura posterior a un deposito seria falso y esconderia movimientos.
     */
    public LocalDate apertura(DSLContext dsl, UUID cuentaId) {
        return Datos.comoSistema(dsl, () -> dsl.fetchOne(
                        """
                                SELECT (LEAST(c.fecha_apertura,
                                              (SELECT MIN(m.registrado_en) FROM nucleo_financiero.movimiento_billetera m
                                                WHERE m.cuenta_billetera_id = c.id))
                                        AT TIME ZONE 'America/La_Paz')::date
                                  FROM nucleo_financiero.cuenta_billetera c WHERE c.id = ?
                                """,
                        cuentaId)
                .get(0, LocalDate.class));
    }

    /**
     * Si a algun dia del periodo, desde que la cuenta existe ({@link #apertura}: la misma fecha que usa el saldo inicial), le
     * falta su cierre. El de hoy siempre falta.
     */
    public boolean hayDiasSinCerrar(
            DSLContext dsl, UUID cuentaId, LocalDate apertura, LocalDate desde, LocalDate hasta) {
        return Datos.comoSistema(dsl, () -> dsl.fetchOne(
                        """
                                SELECT CAST(? AS date) - d.primero + 1 > (
                                           SELECT count(*) FROM nucleo_financiero.saldo_diario_billetera s
                                            WHERE s.cuenta_billetera_id = d.id
                                              AND s.fecha BETWEEN d.primero AND CAST(? AS date))
                                  FROM (SELECT CAST(? AS uuid) AS id,
                                               GREATEST(CAST(? AS date), CAST(? AS date)) AS primero) d
                                """,
                        hasta,
                        hasta,
                        cuentaId,
                        desde,
                        apertura)
                .get(0, Boolean.class));
    }

    public record Cuenta(String numero, Dinero disponible, Dinero retenido) {

        public Dinero total() {
            return disponible.mas(retenido);
        }

        /** Solo las cuatro ultimas: alcanza para que el dueño la reconozca y no para usarla. */
        public String enmascarada() {
            return "****" + numero.substring(Math.max(0, numero.length() - 4));
        }
    }
}
