package bo.aportaya.aportes.infraestructura;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * Lo recaudado de un dia, por moneda (CU-51, backoffice carril A · H8): {@code pago},
 * {@code conciliacion} y {@code excepcion_conciliacion} de este esquema, que nucleo-financiero no lee.
 *
 * <p>El dia llega como intervalo {@code [desde, hasta)} ya cortado en la zona del negocio: esta clase no
 * decide que es «un dia».
 */
@Component
public class RecaudoDiarioRepositorio {

    public List<PorMoneda> porMoneda(DSLContext dsl, OffsetDateTime desde, OffsetDateTime hasta) {
        return dsl.fetch(
                        """
                SELECT p.moneda,
                       sum(p.monto) AS recaudado,
                       COALESCE(sum(p.monto) FILTER (
                           WHERE c.estado IN ('CONCILIADO_AUTOMATICO', 'CONCILIADO_MANUAL')), 0) AS conciliado,
                       COALESCE(sum(e.diferencia), 0) AS excepciones,
                       count(*) AS pagos
                  FROM aportes.pago p
                  LEFT JOIN aportes.conciliacion c ON c.pago_id = p.id
                  LEFT JOIN LATERAL (
                        SELECT sum(abs(x.monto_diferencia)) AS diferencia
                          FROM aportes.excepcion_conciliacion x
                         WHERE x.conciliacion_id = c.id AND x.estado <> 'RESUELTA') e ON true
                 WHERE COALESCE((SELECT h.estado_nuevo FROM aportes.historial_estado_pago h WHERE h.pago_id = p.id
                                  ORDER BY h.fecha_hora DESC, h.id DESC LIMIT 1), p.estado) = 'ACREDITADO'
                   AND COALESCE(p.fecha_hora_acreditacion, (SELECT ha.fecha_hora FROM aportes.historial_estado_pago ha
                                WHERE ha.pago_id = p.id AND ha.estado_nuevo = 'ACREDITADO')) >= ?::timestamptz
                   AND COALESCE(p.fecha_hora_acreditacion, (SELECT ha.fecha_hora FROM aportes.historial_estado_pago ha
                                WHERE ha.pago_id = p.id AND ha.estado_nuevo = 'ACREDITADO')) < ?::timestamptz
                 GROUP BY p.moneda
                 ORDER BY p.moneda
                """,
                        desde,
                        hasta)
                .map(f -> new PorMoneda(
                        f.get("moneda", String.class).trim(),
                        f.get("recaudado", BigDecimal.class),
                        f.get("conciliado", BigDecimal.class),
                        f.get("excepciones", BigDecimal.class),
                        f.get("pagos", Integer.class)));
    }

    /** Excepciones no resueltas de los pagos acreditados del dia, en cualquier moneda. */
    public int excepcionesAbiertas(DSLContext dsl, OffsetDateTime desde, OffsetDateTime hasta) {
        return dsl.fetchOne(
                        """
                SELECT count(*)::int
                  FROM aportes.excepcion_conciliacion x
                  JOIN aportes.conciliacion c ON c.id = x.conciliacion_id
                  JOIN aportes.pago p ON p.id = c.pago_id
                 WHERE x.estado <> 'RESUELTA'
                   AND COALESCE((SELECT h.estado_nuevo FROM aportes.historial_estado_pago h WHERE h.pago_id = p.id
                                  ORDER BY h.fecha_hora DESC, h.id DESC LIMIT 1), p.estado) = 'ACREDITADO'
                   AND COALESCE(p.fecha_hora_acreditacion, (SELECT ha.fecha_hora FROM aportes.historial_estado_pago ha
                                WHERE ha.pago_id = p.id AND ha.estado_nuevo = 'ACREDITADO')) >= ?::timestamptz
                   AND COALESCE(p.fecha_hora_acreditacion, (SELECT ha.fecha_hora FROM aportes.historial_estado_pago ha
                                WHERE ha.pago_id = p.id AND ha.estado_nuevo = 'ACREDITADO')) < ?::timestamptz
                """,
                        desde,
                        hasta)
                .get(0, Integer.class);
    }

    public record PorMoneda(
            String moneda, BigDecimal recaudado, BigDecimal conciliado, BigDecimal excepciones, int pagos) {}

    /**
     * Excepciones no resueltas de los pagos acreditados de un grupo con acreditacion en {@code [desde, hasta)}
     * (F4.L5.M52, R-BIL-12). El grupo es el de la obligacion que el pago salda.
     */
    public int excepcionesAbiertasDelGrupo(
            DSLContext dsl, java.util.UUID grupoId, OffsetDateTime desde, OffsetDateTime hasta) {
        return dsl.fetchOne(
                        """
                SELECT count(*)::int
                  FROM aportes.excepcion_conciliacion x
                  JOIN aportes.conciliacion c ON c.id = x.conciliacion_id
                  JOIN aportes.pago p ON p.id = c.pago_id
                  JOIN aportes.obligacion_aporte o ON o.id = p.obligacion_id
                 WHERE x.estado <> 'RESUELTA'
                   AND o.grupo_id = ?
                   AND COALESCE((SELECT h.estado_nuevo FROM aportes.historial_estado_pago h WHERE h.pago_id = p.id
                                  ORDER BY h.fecha_hora DESC, h.id DESC LIMIT 1), p.estado) = 'ACREDITADO'
                   AND COALESCE(p.fecha_hora_acreditacion, (SELECT ha.fecha_hora FROM aportes.historial_estado_pago ha
                                WHERE ha.pago_id = p.id AND ha.estado_nuevo = 'ACREDITADO')) >= ?::timestamptz
                   AND COALESCE(p.fecha_hora_acreditacion, (SELECT ha.fecha_hora FROM aportes.historial_estado_pago ha
                                WHERE ha.pago_id = p.id AND ha.estado_nuevo = 'ACREDITADO')) < ?::timestamptz
                """,
                        grupoId,
                        desde,
                        hasta)
                .get(0, Integer.class);
    }

    /**
     * Lo aportado por participante en un grupo (dec8, decision de Pablo 2026-12-10, D24): pagos ACREDITADOS (estado
     * vigente segun el historial, como el resto de este repositorio) de obligaciones APORTE_PERIODICO, por el canal que
     * sea MENOS {@code FONDO_GARANTIA} (lo cubierto por el fondo no es aporte del participante). Nunca recargos
     * (RECARGO_MORA), reposiciones, aportes al fondo ni comisiones: son otros {@code tipo}. Un pago reversado deja de
     * estar ACREDITADO y no suma. Ordenado por moneda y participante: la salida es determinista.
     */
    public java.util.List<bo.aportaya.aportes.aplicacion.ConsultarAportadoDelGrupo.DeUnParticipante>
            aportadoPorParticipante(DSLContext dsl, java.util.UUID grupoId) {
        return dsl.fetch(
                        """
                SELECT o.participante_id, p.moneda, sum(p.monto) AS aportado
                  FROM aportes.pago p
                  JOIN aportes.obligacion_aporte o ON o.id = p.obligacion_id
                 WHERE o.grupo_id = ?
                   AND o.tipo = 'APORTE_PERIODICO'
                   AND p.canal <> 'FONDO_GARANTIA'
                   AND COALESCE((SELECT h.estado_nuevo FROM aportes.historial_estado_pago h WHERE h.pago_id = p.id
                                  ORDER BY h.fecha_hora DESC, h.id DESC LIMIT 1), p.estado) = 'ACREDITADO'
                 GROUP BY o.participante_id, p.moneda
                 ORDER BY p.moneda, o.participante_id
                """,
                        grupoId)
                .map(f -> new bo.aportaya.aportes.aplicacion.ConsultarAportadoDelGrupo.DeUnParticipante(
                        f.get("moneda", String.class).trim(),
                        f.get("participante_id", java.util.UUID.class),
                        f.get("aportado", BigDecimal.class)));
    }

    /**
     * La obligacion tal como la afirma aportes para declarar un incumplimiento (dec9 lote5, H3.S1.M1). Los dias de mora se
     * cuentan a {@code hoy}, desde el fin de la gracia. Una cuota {@code ANULADO} (la de quien se retiro) conserva su saldo
     * en la fila, pero ya no se debe: se contesta cero.
     */
    public java.util.Optional<bo.aportaya.aportes.aplicacion.ConsultarObligacionParaDeclaracion.Obligacion>
            obligacionParaDeclaracion(DSLContext dsl, java.util.UUID obligacionId, java.time.LocalDate hoy) {
        return dsl
                .fetch(
                        """
                SELECT o.id, o.grupo_id, o.periodo_id, o.cupo_id, o.participante_id, o.moneda, o.estado, o.fecha_fin_gracia,
                       d.saldo,
                       CASE WHEN d.saldo > 0 THEN GREATEST(CAST(? AS date) - o.fecha_fin_gracia, 0) ELSE 0 END AS dias,
                       NOT (true
                """
                                + PagoEnProcesoRepositorio.SIN_PAGO_EN_PROCESO
                                + """
                       ) AS pago_en_proceso
                  FROM aportes.obligacion_aporte o
                 CROSS JOIN LATERAL (
                       SELECT CASE WHEN o.estado IN ('PENDIENTE', 'PAGADO_PARCIAL', 'VENCIDO', 'EN_MORA')
                                   THEN o.saldo_pendiente ELSE 0.00 END AS saldo) d
                 WHERE o.id = ?
                """,
                        hoy,
                        obligacionId)
                .stream()
                .findFirst()
                .map(f -> new bo.aportaya.aportes.aplicacion.ConsultarObligacionParaDeclaracion.Obligacion(
                        f.get("id", java.util.UUID.class),
                        f.get("grupo_id", java.util.UUID.class),
                        f.get("periodo_id", java.util.UUID.class),
                        f.get("cupo_id", java.util.UUID.class),
                        f.get("participante_id", java.util.UUID.class),
                        f.get("saldo", BigDecimal.class),
                        f.get("moneda", String.class).trim(),
                        f.get("dias", Integer.class),
                        f.get("estado", String.class),
                        f.get("fecha_fin_gracia", java.time.LocalDate.class),
                        f.get("pago_en_proceso", Boolean.class)));
    }
}
