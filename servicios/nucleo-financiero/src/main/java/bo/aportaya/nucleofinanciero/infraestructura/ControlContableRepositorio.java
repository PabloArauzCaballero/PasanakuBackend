package bo.aportaya.nucleofinanciero.infraestructura;

import bo.aportaya.nucleofinanciero.dominio.ClaseDeOperacion;
import bo.aportaya.nucleofinanciero.dominio.MovimientoDelLibro;
import bo.aportaya.nucleofinanciero.dominio.MovimientoDelLibro.Asiento;
import bo.aportaya.nucleofinanciero.dominio.MovimientoDelLibro.Grupo;
import bo.aportaya.nucleofinanciero.dominio.PeriodoDeControl;
import bo.aportaya.nucleofinanciero.dominio.SituacionContable;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.Field;
import org.jooq.Record;
import org.jooq.SQL;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/**
 * CU-192 · los movimientos de billetera cruzados con el mayor. Solo {@code SELECT}.
 *
 * <p>Un movimiento llega a su asiento por mas de un camino, y mirar uno solo inventaria faltantes:
 *
 * <ol>
 *   <li>{@code asiento_contable_id}: el movimiento nacio enlazado (recarga, retiro, aporte, reembolso, reverso).
 *   <li>{@code origen_id} del asiento = la transaccion: el asiento llego despues, por evento (compra a un negocio).
 *   <li>Devolucion del fondo: un solo asiento, por el total, para los movimientos de todas las personas.
 *   <li>Reverso cuyo contra-asiento llego por evento: es el que reversa al asiento del movimiento original.
 * </ol>
 */
@Component
public class ControlContableRepositorio {

    /**
     * {@code coincide}: el asiento es en la moneda del movimiento y lo que mueve entre cuentas es su importe. Se mira lo que queda
     * en cada cuenta y no la suma del debe: en una cobertura el fondo pone la cuota y le nace la deuda del moroso, asi que su cuenta
     * aparece dos veces y el debe suma el doble. La transferencia de una persona a otra (y su reverso) va contra una sola cuenta: ahi, y solo ahi, se mira lo que suma cada lado. El de una devolucion del
     * fondo cubre a varias personas, asi que se compara con la suma de los movimientos que nacieron de ese mismo fondo.
     */
    private static final String CON_COINCIDENCIA =
            """
            SELECT x.*, CASE WHEN x.asiento_id IS NULL THEN NULL ELSE
                     (SELECT count(*) > 0 AND bool_and(c.en_la_moneda)
                             AND CASE WHEN count(*) = 1 AND x.tipo_que_manda = 'TRANSFERENCIA_P2P'
                                 THEN sum(c.debe) = x.esperado AND sum(c.haber) = x.esperado
                                 ELSE sum(greatest(c.debe - c.haber, 0)) = x.esperado
                                  AND sum(greatest(c.haber - c.debe, 0)) = x.esperado END
                        FROM (SELECT bool_and(mc.moneda = x.moneda) AS en_la_moneda, sum(mc.debe) AS debe, sum(mc.haber) AS haber
                                FROM nucleo_financiero.movimiento_contable mc WHERE mc.asiento_id = x.asiento_id
                               GROUP BY mc.cuenta_id) c) END AS coincide
              FROM (SELECT y.*,
                           CASE WHEN y.tipo = 'DEVOLUCION' AND y.enlazado IS NULL AND y.asiento_id IS NOT NULL THEN
                             (SELECT sum(d.monto_total) FROM nucleo_financiero.transaccion_billetera d
                               WHERE d.origen_id = y.origen_id AND d.tipo = 'DEVOLUCION' AND d.moneda = y.moneda
                                 AND d.asiento_contable_id IS NULL AND d.estado IN ('APLICADA', 'REVERSADA'))
                           ELSE y.monto_total END AS esperado
                      FROM ({0} {1}) y {1}) x {1}
            """;

    private static final String MOVIMIENTOS =
            """
            SELECT t.id, t.secuencia, t.tipo, t.moneda, t.monto_total, t.ocurrida_en, t.origen_id,
                   t.asiento_contable_id AS enlazado,
                   COALESCE(o.tipo, t.tipo) AS tipo_que_manda,
                   COALESCE(
                     t.asiento_contable_id,
                     (SELECT a.id FROM nucleo_financiero.asiento_contable a
                       WHERE a.origen_id = t.id AND a.asiento_reversa_id IS NULL ORDER BY a.numero LIMIT 1),
                     CASE t.tipo
                       WHEN 'DEVOLUCION' THEN
                         (SELECT a.id FROM nucleo_financiero.asiento_contable a
                           WHERE a.origen_id = t.origen_id AND a.origen_tipo = 'AJUSTE'
                             AND a.asiento_reversa_id IS NULL ORDER BY a.numero LIMIT 1)
                       WHEN 'REVERSO' THEN
                         (SELECT r.id FROM nucleo_financiero.asiento_contable a
                            JOIN nucleo_financiero.asiento_contable r ON r.asiento_reversa_id = a.id
                           WHERE a.origen_id = t.origen_id ORDER BY r.numero LIMIT 1)
                     END) AS asiento_id
              FROM nucleo_financiero.transaccion_billetera t
              LEFT JOIN nucleo_financiero.transaccion_billetera o ON t.tipo = 'REVERSO' AND o.id = t.origen_id
             WHERE t.estado IN ('APLICADA', 'REVERSADA') AND {0}
            """;

    private static SQL movimientos(Condition cuales) {
        return DSL.sql(CON_COINCIDENCIA, DSL.sql(MOVIMIENTOS, cuales), DSL.sql(""));
    }

    /**
     * Para recorrer un periodo entero: {@code OFFSET 0} hace que el asiento de cada movimiento se busque una sola vez y no en
     * cada lugar que lo nombra (con 400 000 movimientos, la mitad del tiempo). En un listado sobra: impide cortar en la pagina.
     */
    private static SQL movimientosDeUnaPasada(Condition cuales) {
        return DSL.sql(CON_COINCIDENCIA, DSL.sql(MOVIMIENTOS, cuales), DSL.sql("OFFSET 0"));
    }

    private static Condition delPeriodo(PeriodoDeControl p) {
        return DSL.condition("t.ocurrida_en >= ?::timestamptz AND t.ocurrida_en < ?::timestamptz", p.inicio(), p.fin());
    }

    /** Los movimientos de esas operaciones y los reversos de esos movimientos, cada uno bajo la operacion pedida. */
    public Map<UUID, List<MovimientoDelLibro>> deOperaciones(
            DSLContext dsl, ClaseDeOperacion clase, Collection<UUID> operaciones) {
        UUID[] ids = operaciones.toArray(UUID[]::new);
        Field<UUID> pedida = DSL.field(clase.origenDeBilletera().isPresent() ? "p.origen_id" : "p.id", UUID.class);
        Condition propias = clase.origenDeBilletera()
                .map(origen -> DSL.condition("p.origen_tipo = ?", origen))
                .orElse(DSL.trueCondition())
                .and(pedida.eq(DSL.any(ids)));
        var filas = dsl.fetch(
                """
                WITH pedidas AS (
                  SELECT p.id, {0} AS pedida FROM nucleo_financiero.transaccion_billetera p WHERE {1}),
                todas AS (
                  SELECT id, pedida FROM pedidas
                  UNION
                  SELECT r.id, x.pedida FROM pedidas x
                    JOIN nucleo_financiero.transaccion_billetera r ON r.origen_id = x.id AND r.tipo = 'REVERSO')
                SELECT m.*, w.pedida, n.numero FROM todas w
                  JOIN LATERAL ({2}) m ON TRUE
                  LEFT JOIN nucleo_financiero.asiento_contable n ON n.id = m.asiento_id
                 ORDER BY m.secuencia
                """,
                pedida, propias, movimientos(DSL.condition("t.id = w.id")));
        return filas.intoGroups(f -> f.get("pedida", UUID.class), ControlContableRepositorio::movimiento);
    }

    /** El asiento que cada operacion de otro servicio dejo en el mayor (la entrega: {@code origen_id} = su id). */
    public Map<UUID, Asiento> asientosDeOrigen(DSLContext dsl, String origenTipo, Collection<UUID> origenes) {
        var salida = new HashMap<UUID, Asiento>();
        dsl.fetch(
                        """
                        SELECT origen_id, id, numero FROM nucleo_financiero.asiento_contable
                         WHERE origen_tipo = ? AND origen_id = ANY (?::uuid[]) AND asiento_reversa_id IS NULL
                         ORDER BY numero DESC
                        """,
                        origenTipo,
                        origenes.toArray(UUID[]::new))
                .forEach(f -> salida.put(
                        f.get("origen_id", UUID.class),
                        new Asiento(f.get("id", UUID.class), f.get("numero", Long.class))));
        return salida;
    }

    /** Los que no tienen asiento o tienen uno que no coincide; con {@code situacion}, solo esos. */
    public List<MovimientoDelLibro> porRevisar(
            DSLContext dsl,
            PeriodoDeControl periodo,
            Optional<SituacionContable> situacion,
            Optional<Long> antesDeSecuencia,
            int limite) {
        return dsl.fetch(
                        """
                        SELECT m.*, n.numero FROM ({0}) m
                          LEFT JOIN nucleo_financiero.asiento_contable n ON n.id = m.asiento_id
                         WHERE {1} ORDER BY m.secuencia DESC LIMIT {2}
                        """,
                        movimientos(delPeriodo(periodo)
                                .and("t.secuencia < ?::bigint", antesDeSecuencia.orElse(Long.MAX_VALUE))),
                        situacion.map(ControlContableRepositorio::solo).orElse(DSL.condition("m.coincide IS NOT TRUE")),
                        DSL.inline(limite))
                .map(ControlContableRepositorio::movimiento);
    }

    private static Condition solo(SituacionContable situacion) {
        Condition sinAsiento = DSL.condition("m.asiento_id IS NULL");
        Condition sinRegla = DSL.field("m.tipo_que_manda", String.class).in(SituacionContable.TIPOS_SIN_REGLA);
        return switch (situacion) {
            case SIN_ASIENTO -> sinAsiento.andNot(sinRegla);
            case SIN_REGLA_CONTABLE -> sinAsiento.and(sinRegla);
            case ASIENTO_NO_COINCIDE -> DSL.condition("m.coincide IS FALSE");
            case ASENTADA, SIN_MOVIMIENTO -> throw new IllegalArgumentException("No es algo por revisar: " + situacion);
        };
    }

    /** Lo que hay que revisar, agrupado por tipo, situacion y moneda. */
    public List<Grupo> resumenPorRevisar(DSLContext dsl, PeriodoDeControl periodo) {
        return dsl.fetch(
                        """
                        SELECT m.tipo, m.tipo_que_manda, m.moneda, m.coincide, count(*) AS cantidad,
                               sum(m.monto_total) AS importe
                          FROM ({0}) m WHERE m.coincide IS NOT TRUE
                         GROUP BY m.tipo, m.tipo_que_manda, m.moneda, m.coincide
                         ORDER BY m.tipo, m.tipo_que_manda, m.moneda, m.coincide
                        """,
                        movimientosDeUnaPasada(delPeriodo(periodo)))
                .map(f -> new Grupo(
                        f.get("tipo", String.class),
                        situacion(f),
                        f.get("cantidad", Long.class),
                        dinero(f, "importe")));
    }

    private static SituacionContable situacion(Record f) {
        return SituacionContable.de(
                Optional.ofNullable(f.get("coincide", Boolean.class)), f.get("tipo_que_manda", String.class));
    }

    public long movimientosDe(DSLContext dsl, PeriodoDeControl periodo) {
        return dsl.fetchOne(
                        """
                        SELECT count(*) AS n FROM nucleo_financiero.transaccion_billetera t
                         WHERE t.estado IN ('APLICADA', 'REVERSADA') AND t.ocurrida_en >= ?::timestamptz AND t.ocurrida_en < ?::timestamptz
                        """,
                        periodo.inicio(),
                        periodo.fin())
                .get("n", Long.class);
    }

    public CuentaDeAsientos contarAsientos(DSLContext dsl, PeriodoDeControl periodo) {
        return dsl.fetchOne(
                        """
                        SELECT count(*) AS revisados, count(*) FILTER (WHERE x.roto) AS rotos FROM (
                          SELECT count(m.id) < 2 OR count(DISTINCT m.moneda) > 1
                                 OR COALESCE(sum(m.debe), 0) <> COALESCE(sum(m.haber), 0) AS roto
                            FROM nucleo_financiero.asiento_contable a
                            LEFT JOIN nucleo_financiero.movimiento_contable m ON m.asiento_id = a.id
                           WHERE a.fecha >= ?::timestamptz AND a.fecha < ?::timestamptz GROUP BY a.id) x
                        """,
                        periodo.inicio(),
                        periodo.fin())
                .map(f -> new CuentaDeAsientos(f.get("revisados", Long.class), f.get("rotos", Long.class)));
    }

    public record CuentaDeAsientos(long revisados, long noCuadran) {}

    private static MovimientoDelLibro movimiento(Record f) {
        String tipo = f.get("tipo", String.class);
        UUID id = f.get("id", UUID.class);
        var asiento = Optional.ofNullable(f.get("asiento_id", UUID.class))
                .map(a -> new Asiento(a, f.get("numero", Long.class)));
        var clase = ClaseDeOperacion.delMovimiento(tipo);
        return new MovimientoDelLibro(
                id,
                f.get("secuencia", Long.class),
                tipo,
                dinero(f, "monto_total"),
                f.get("ocurrida_en", OffsetDateTime.class),
                situacion(f),
                clase,
                clase == ClaseDeOperacion.MOVIMIENTO ? id : f.get("origen_id", UUID.class),
                asiento);
    }

    private static Dinero dinero(Record f, String columna) {
        return Dinero.de(
                f.get(columna, BigDecimal.class),
                Moneda.valueOf(f.get("moneda", String.class).strip()));
    }
}
