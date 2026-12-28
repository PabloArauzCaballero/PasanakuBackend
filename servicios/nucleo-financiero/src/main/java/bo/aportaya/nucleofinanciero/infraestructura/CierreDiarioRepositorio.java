package bo.aportaya.nucleofinanciero.infraestructura;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/** {@code cierre_diario} y los asientos que lo bloquean. */
@Component
public class CierreDiarioRepositorio {

    public Optional<Cierre> delDia(DSLContext dsl, LocalDate fecha) {
        Record fila = dsl.select(DSL.field("id", UUID.class), DSL.field("cuadrado", Boolean.class))
                .from(DSL.table(DSL.name("nucleo_financiero", "cierre_diario")))
                .where(DSL.field("fecha", LocalDate.class).eq(fecha))
                .fetchOne();
        return Optional.ofNullable(fila)
                .map(f -> new Cierre(f.get("id", UUID.class), f.get("cuadrado", Boolean.class)));
    }

    /** Cuantos dias de {@code [desde, hasta]} quedaron cuadrados y no reabiertos. */
    public long cuadradosEntre(DSLContext dsl, LocalDate desde, LocalDate hasta) {
        return dsl.fetchSingle(
                        """
                        SELECT count(*) FROM nucleo_financiero.cierre_diario
                         WHERE fecha BETWEEN ? AND ? AND cuadrado AND reabierto_en IS NULL
                        """,
                        desde,
                        hasta)
                .get(0, Long.class);
    }

    /** Si hasta ese dia se cerro alguna vez un dia: sin ninguno no hay cierres que medir. */
    public boolean huboAlgunCierre(DSLContext dsl, LocalDate hasta) {
        return dsl.fetchSingle("SELECT EXISTS (SELECT 1 FROM nucleo_financiero.cierre_diario WHERE fecha <= ?)", hasta)
                .get(0, Boolean.class);
    }

    /**
     * Los asientos del dia que siguen en borrador.
     *
     * <p>Un asiento sin confirmar significa que la contabilidad del dia todavia se
     * esta escribiendo, y firmar un cierre sobre libros abiertos es firmar un numero
     * que va a cambiar.
     */
    public int asientosSinConfirmar(DSLContext dsl, LocalDate fecha) {
        Integer cuantos = (Integer) dsl.fetchOne(
                        """
                        SELECT count(*)::int FROM nucleo_financiero.asiento_contable
                         WHERE (fecha AT TIME ZONE 'America/La_Paz')::date = ? AND estado = 'BORRADOR'
                        """,
                        fecha)
                .get(0);
        return cuantos == null ? 0 : cuantos;
    }

    /** De a un cierre por vez: el segundo espera al primero y encuentra el dia ya cerrado. */
    public void esperarTurno(DSLContext dsl) {
        dsl.execute("SELECT pg_advisory_xact_lock(hashtextextended(?, 0::bigint))", "cierre_diario");
    }

    public Optional<LocalDate> ultimoCerrado(DSLContext dsl) {
        return Optional.ofNullable(dsl.fetchOne("SELECT max(fecha) FROM nucleo_financiero.cierre_diario")
                .get(0, LocalDate.class));
    }

    /**
     * Lo que tenia cada cuenta al terminar ese dia: sus movimientos registrados antes de {@code fin}, y lo que en ese momento
     * seguia retenido. No es el saldo de ahora: el dia se cierra despues de terminar, cuando ya pudo moverse mas plata.
     *
     * <p>Entran todas las que existian ese dia, tambien una que hoy esta bloqueada: su plata sigue en el libro.
     */
    public List<SaldoDelDia> saldosDelDia(DSLContext dsl, OffsetDateTime inicio, OffsetDateTime fin) {
        return Datos.comoSistema(dsl, () -> dsl.fetch(
                        """
                                SELECT c.id, c.moneda, COALESCE(m.saldo, 0) AS saldo, COALESCE(r.retenido, 0) AS retenido,
                                       COALESCE(m.del_dia, 0)::int AS movimientos
                                  FROM nucleo_financiero.cuenta_billetera c
                                  LEFT JOIN (SELECT cuenta_billetera_id,
                                                    SUM(CASE WHEN sentido = 'CREDITO' THEN monto ELSE -monto END) AS saldo,
                                                    count(*) FILTER (WHERE registrado_en >= CAST(? AS timestamptz)) AS del_dia
                                               FROM nucleo_financiero.movimiento_billetera
                                              WHERE registrado_en < CAST(? AS timestamptz)
                                              GROUP BY cuenta_billetera_id) m ON m.cuenta_billetera_id = c.id
                                  LEFT JOIN (SELECT cuenta_billetera_id, SUM(monto) AS retenido
                                               FROM nucleo_financiero.retencion_saldo
                                              WHERE creada_en < CAST(? AS timestamptz)
                                                AND (estado = 'VIGENTE' OR liberada_en >= CAST(? AS timestamptz))
                                              GROUP BY cuenta_billetera_id) r ON r.cuenta_billetera_id = c.id
                                 WHERE (c.fecha_apertura < CAST(? AS timestamptz) OR m.cuenta_billetera_id IS NOT NULL)
                                   AND (c.fecha_cierre IS NULL OR c.fecha_cierre >= CAST(? AS timestamptz))
                                 ORDER BY c.id
                                """,
                        inicio,
                        fin,
                        fin,
                        fin,
                        fin,
                        inicio)
                .map(f -> {
                    Moneda moneda = Moneda.valueOf(f.get("moneda", String.class));
                    Dinero retenido = Dinero.de(f.get("retenido", BigDecimal.class), moneda);
                    return new SaldoDelDia(
                            f.get("id", UUID.class),
                            Dinero.de(f.get("saldo", BigDecimal.class), moneda).menos(retenido),
                            retenido,
                            f.get("movimientos", Integer.class));
                }));
    }

    public UUID registrar(
            DSLContext dsl,
            LocalDate fecha,
            BigDecimal totalRecaudado,
            BigDecimal totalConciliado,
            BigDecimal totalExcepciones,
            Optional<String> moneda,
            int cantidadPagos,
            boolean cuadrado,
            UUID cerradoPor,
            OffsetDateTime ahora) {

        UUID id = UUID.randomUUID();
        dsl.insertInto(DSL.table(DSL.name("nucleo_financiero", "cierre_diario")))
                .set(DSL.field("id", UUID.class), id)
                .set(DSL.field("fecha", LocalDate.class), fecha)
                .set(DSL.field("total_recaudado", BigDecimal.class), totalRecaudado)
                .set(DSL.field("total_conciliado", BigDecimal.class), totalConciliado)
                .set(DSL.field("total_excepciones", BigDecimal.class), totalExcepciones)
                // EJEC-7: la moneda del recaudo del dia (91.1.2). NULL solo si el dia no tuvo recaudo.
                .set(DSL.field("moneda", String.class), moneda.orElse(null))
                .set(DSL.field("cantidad_pagos", Integer.class), cantidadPagos)
                .set(DSL.field("cuadrado", Boolean.class), cuadrado)
                .set(DSL.field("cerrado_por", UUID.class), cerradoPor)
                .set(DSL.field("cerrado_en", OffsetDateTime.class), ahora)
                .execute();
        return id;
    }

    public record Cierre(UUID id, boolean cuadrado) {}

    public record SaldoDelDia(UUID cuentaId, Dinero disponible, Dinero retenido, int movimientos) {}
}
