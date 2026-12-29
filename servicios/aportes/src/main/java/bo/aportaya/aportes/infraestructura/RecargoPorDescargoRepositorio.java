package bo.aportaya.aportes.infraestructura;

import bo.aportaya.aportes.dominio.RecargoImprocedente;
import bo.aportaya.aportes.dominio.RecargoImprocedente.Pedido;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * Los recargos por mora de las cuotas cuyo atraso {@code garantia} desestimo. La cuota queda marcada en
 * {@code evento_consumido}: con la marca, el recargo no se crea, no se cobra y, si ya se pago, espera que se devuelva.
 */
@Component
public class RecargoPorDescargoRepositorio {

    /** Por cuota, no por aviso: descargo y apelacion dejan la misma. */
    public static final String MARCA = "aportes.recargo-improcedente";

    /** Por recargo: ya se le dijo a la persona. */
    public static final String AVISADO = "aportes.recargo-improcedente.avisado";

    /** Para una consulta sobre la cuota {@code obligacion_aporte o}: nadie le dio la razon a la persona por ese atraso. */
    static final String SIN_DESESTIMAR =
            " AND NOT EXISTS (SELECT 1 FROM aportes.evento_consumido m WHERE m.id_evento = o.id"
                    + " AND m.consumidor = '" + MARCA + "') ";

    private static final String MARCADO =
            """
              JOIN aportes.evento_consumido m ON m.id_evento = o.obligacion_origen_id AND m.consumidor = ?
             WHERE o.tipo = 'RECARGO_MORA'
            """;

    /** La corrida diaria que crea recargos y el aviso que los quita no se cruzan: el segundo ve lo que hizo el primero. */
    public void turno(DSLContext dsl) {
        dsl.execute("SELECT pg_advisory_xact_lock(hashtextextended('aportes.recargos-por-mora', 0))");
    }

    /** El expediente puede ser sobre el recargo mismo: la marca va siempre en la cuota de la que salio. */
    public UUID cuotaDe(DSLContext dsl, UUID obligacionId) {
        return dsl.fetchOptional(
                        "SELECT obligacion_origen_id FROM aportes.obligacion_aporte WHERE id = ? AND tipo = 'RECARGO_MORA'",
                        obligacionId)
                .map(f -> f.get(0, UUID.class))
                .orElse(obligacionId);
    }

    public List<UUID> deLaCuota(DSLContext dsl, UUID cuotaId) {
        return dsl.fetch(
                        "SELECT id FROM aportes.obligacion_aporte WHERE obligacion_origen_id = ? AND tipo = 'RECARGO_MORA' ORDER BY id",
                        cuotaId)
                .map(f -> f.get(0, UUID.class));
    }

    /** Marcados, sin un pago esperando el debito, y que siguen vivos o de los que no se aviso. */
    public List<UUID> porTerminar(DSLContext dsl, int limite) {
        return dsl.fetch(
                        """
                        SELECT o.id FROM aportes.obligacion_aporte o
                        """
                                + MARCADO
                                + """
                               AND (o.estado NOT IN ('PAGADO', 'ANULADO', 'CONDONADO', 'EXONERADO', 'CUBIERTO_POR_GARANTIA')
                                    OR NOT EXISTS (SELECT 1 FROM aportes.evento_consumido a
                                                    WHERE a.id_evento = o.id AND a.consumidor = ?))
                            """
                                + PagoEnProcesoRepositorio.SIN_PAGO_EN_PROCESO
                                + " ORDER BY o.id LIMIT ?",
                        MARCA,
                        AVISADO,
                        limite)
                .map(f -> f.get(0, UUID.class));
    }

    public boolean improcedente(DSLContext dsl, UUID recargoId) {
        return !dsl.fetch(
                        """
                        SELECT 1 FROM aportes.obligacion_aporte o
                        """
                                + MARCADO + " AND o.id = ?",
                        MARCA,
                        recargoId)
                .isEmpty();
    }

    /** Quien hizo el ultimo pago de ese recargo: a quien avisarle si el aviso de {@code garantia} ya paso. */
    public Optional<UUID> quienPago(DSLContext dsl, UUID recargoId) {
        return dsl.fetchOptional(
                        "SELECT registrado_por FROM aportes.pago WHERE obligacion_id = ? ORDER BY fecha_hora_pago DESC, id DESC LIMIT 1",
                        recargoId)
                .map(f -> f.get(0, UUID.class));
    }

    /** Los pagos de recargos improcedentes que todavia no volvieron, por fecha. {@code soloEste}: nada mas ese pago. */
    public List<RecargoImprocedente> porDevolver(
            DSLContext dsl, Optional<UUID> soloEste, Optional<UUID> despuesDe, int limite) {
        return dsl.fetch(
                        """
                        WITH pagados AS (
                          SELECT p.id, o.id AS recargo_id, o.grupo_id, p.moneda, p.fecha_hora_pago, p.canal,
                                 p.monto - COALESCE((SELECT sum(r.monto) FROM aportes.reembolso r
                                                      WHERE r.pago_id = p.id AND COALESCE((SELECT h.estado_nuevo FROM aportes.historial_estado_reembolso h
                                              WHERE h.reembolso_id = r.id ORDER BY h.fecha_hora DESC, h.id DESC LIMIT 1), r.estado) IN ('APROBADO', 'EJECUTADO')), 0) AS falta
                            FROM aportes.obligacion_aporte o
                            JOIN aportes.pago p ON p.obligacion_id = o.id
                        """
                                + MARCADO
                                + """
                             AND COALESCE((SELECT h.estado_nuevo FROM aportes.historial_estado_pago h
                                            WHERE h.pago_id = p.id ORDER BY h.fecha_hora DESC, h.id DESC LIMIT 1), p.estado)
                                 IN ('ACREDITADO', 'CONCILIADO')
                             AND NOT EXISTS (SELECT 1 FROM aportes.evento_consumido c
                                              WHERE c.id_evento = p.id AND c.consumidor = ?))
                        SELECT x.*, s.id AS reembolso_id, s.solicitado_por, s.fecha_solicitud
                          FROM pagados x
                          LEFT JOIN LATERAL (
                            SELECT r.id, r.solicitado_por, r.fecha_solicitud FROM aportes.reembolso r
                             WHERE r.pago_id = x.id AND COALESCE((SELECT h.estado_nuevo FROM aportes.historial_estado_reembolso h
                                              WHERE h.reembolso_id = r.id ORDER BY h.fecha_hora DESC, h.id DESC LIMIT 1), r.estado) = 'SOLICITADO'
                             ORDER BY r.fecha_solicitud, r.id LIMIT 1) s ON true
                         WHERE x.falta > 0
                           AND (?::uuid IS NULL OR x.id = ?::uuid)
                           AND (?::uuid IS NULL OR (x.fecha_hora_pago, x.id) >
                                 (SELECT q.fecha_hora_pago, q.id FROM aportes.pago q WHERE q.id = ?::uuid))
                         ORDER BY x.fecha_hora_pago, x.id LIMIT ?
                        """,
                        MARCA,
                        CierreDeAportesRepositorio.MARCA_PAGO_CERRADO,
                        soloEste.orElse(null),
                        soloEste.orElse(null),
                        despuesDe.orElse(null),
                        despuesDe.orElse(null),
                        limite)
                .map(f -> new RecargoImprocedente(
                        f.get("id", UUID.class),
                        f.get("recargo_id", UUID.class),
                        f.get("grupo_id", UUID.class),
                        Dinero.de(
                                f.get("falta", BigDecimal.class).toPlainString(),
                                Moneda.valueOf(f.get("moneda", String.class).trim())),
                        f.get("fecha_hora_pago", OffsetDateTime.class),
                        f.get("canal", String.class),
                        Optional.ofNullable(f.get("reembolso_id", UUID.class))
                                .map(id -> new Pedido(
                                        id,
                                        f.get("solicitado_por", UUID.class),
                                        f.get("fecha_solicitud", OffsetDateTime.class)))));
    }
}
