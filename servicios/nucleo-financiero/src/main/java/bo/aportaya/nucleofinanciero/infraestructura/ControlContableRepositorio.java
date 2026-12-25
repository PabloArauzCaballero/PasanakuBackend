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
import org.jooq.DSLContext;
import org.jooq.Record;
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

    private static final String MOVIMIENTOS =
            """
            SELECT t.id, t.secuencia, t.tipo, t.moneda, t.monto_total, t.ocurrida_en, t.origen_id,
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
             WHERE t.estado IN ('APLICADA', 'REVERSADA')
            """;

    /** Los movimientos de esas operaciones y los reversos de esos movimientos, cada uno bajo la operacion pedida. */
    public Map<UUID, List<MovimientoDelLibro>> deOperaciones(
            DSLContext dsl, ClaseDeOperacion clase, Collection<UUID> operaciones) {
        UUID[] ids = operaciones.toArray(UUID[]::new);
        var origen = clase.origenDeBilletera();
        String propios =
                origen.isPresent() ? "p.origen_tipo = ? AND p.origen_id = ANY (?::uuid[])" : "p.id = ANY (?::uuid[])";
        String pedida = origen.isPresent() ? "p.origen_id" : "p.id";
        String sql =
                """
                WITH pedidas AS (
                  SELECT p.id, %s AS pedida FROM nucleo_financiero.transaccion_billetera p WHERE %s),
                todas AS (
                  SELECT id, pedida FROM pedidas
                  UNION
                  SELECT r.id, x.pedida FROM pedidas x
                    JOIN nucleo_financiero.transaccion_billetera r ON r.origen_id = x.id AND r.tipo = 'REVERSO')
                SELECT m.*, w.pedida, n.numero FROM todas w
                  JOIN LATERAL (%s AND t.id = w.id) m ON TRUE
                  LEFT JOIN nucleo_financiero.asiento_contable n ON n.id = m.asiento_id
                 ORDER BY m.secuencia
                """
                        .formatted(pedida, propios, MOVIMIENTOS);
        var filas = origen.isPresent() ? dsl.fetch(sql, origen.get(), ids) : dsl.fetch(sql, (Object) ids);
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

    /** @param conRegla {@code true} solo los que deberian tener asiento, {@code false} solo los de tipo sin definir */
    public List<MovimientoDelLibro> sinAsiento(
            DSLContext dsl,
            PeriodoDeControl periodo,
            Optional<Boolean> conRegla,
            Optional<Long> antesDeSecuencia,
            int limite) {
        String sql = "SELECT m.*, NULL::bigint AS numero FROM (" + MOVIMIENTOS
                + """
                   AND t.ocurrida_en >= ?::timestamptz AND t.ocurrida_en < ?::timestamptz AND t.secuencia < ?::bigint) m
                 WHERE m.asiento_id IS NULL
                   AND (?::boolean IS NULL OR ?::boolean = (m.tipo_que_manda <> ALL (?::text[])))
                 ORDER BY m.secuencia DESC LIMIT ?::int
                """;
        return dsl.fetch(
                        sql,
                        periodo.inicio(),
                        periodo.fin(),
                        antesDeSecuencia.orElse(Long.MAX_VALUE),
                        conRegla.orElse(null),
                        conRegla.orElse(null),
                        SituacionContable.TIPOS_SIN_REGLA.toArray(String[]::new),
                        limite)
                .map(ControlContableRepositorio::movimiento);
    }

    /** Lo que falta, agrupado por tipo, situacion y moneda. */
    public List<Grupo> resumenSinAsiento(DSLContext dsl, PeriodoDeControl periodo) {
        String sql =
                "SELECT m.tipo, m.tipo_que_manda, m.moneda, count(*) AS cantidad, sum(m.monto_total) AS importe FROM ("
                        + MOVIMIENTOS
                        + """
                   AND t.ocurrida_en >= ?::timestamptz AND t.ocurrida_en < ?::timestamptz) m
                 WHERE m.asiento_id IS NULL
                 GROUP BY m.tipo, m.tipo_que_manda, m.moneda ORDER BY m.tipo, m.tipo_que_manda, m.moneda
                """;
        return dsl.fetch(sql, periodo.inicio(), periodo.fin())
                .map(f -> new Grupo(
                        f.get("tipo", String.class),
                        SituacionContable.de(false, f.get("tipo_que_manda", String.class)),
                        f.get("cantidad", Long.class),
                        dinero(f, "importe")));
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
                SituacionContable.de(asiento.isPresent(), f.get("tipo_que_manda", String.class)),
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
