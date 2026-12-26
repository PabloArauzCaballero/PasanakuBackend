package bo.aportaya.aportes.infraestructura;

import bo.aportaya.aportes.dominio.Compromiso;
import bo.aportaya.aportes.dominio.EstadoDePagos;
import java.math.BigDecimal;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * Lo que otros servicios necesitan saber de un participante y no pueden leer.
 *
 * <p>Grupos pregunta si esta al dia antes de permitir una permuta; nucleo-financiero
 * pregunta si tiene obligaciones abiertas antes de cerrarle la billetera. Ninguno de
 * los dos puede mirar {@code aportes.obligacion_aporte} (invariante 11), asi que este
 * repositorio arma la respuesta y el contrato la publica.
 *
 * <p>Los estados que cuentan como deuda salen del CHECK de la tabla, no de una lista
 * paralela: EN_MORA y VENCIDO son deuda; PENDIENTE y PROGRAMADO son futuro, no atraso. De una
 * PAGADO_PARCIAL falta su saldo: tambien es futuro (vencida ya figura EN_MORA).
 *
 * <p>{@code vencido} mira la fecha y no el estado: incluye la cuota que ya vencio y esta en su plazo de gracia, que todavia no es
 * mora pero no se anula si su titular se va.
 */
@Component
public class EstadoDelParticipanteRepositorio {

    private static final String CONSULTA =
            """
            SELECT
              COALESCE(SUM(o.monto_pagado), 0)                                        AS total_aportado,
              COALESCE(SUM(o.saldo_pendiente) FILTER (
                        WHERE o.estado IN ('EN_MORA', 'VENCIDO')), 0)                 AS deuda_vigente,
              COALESCE(SUM(o.saldo_pendiente) FILTER (
                        WHERE o.estado IN ('EN_MORA', 'VENCIDO')
                           OR (o.estado IN ('PENDIENTE', 'PROGRAMADO', 'PAGADO_PARCIAL', 'REPROGRAMADO')
                               AND o.fecha_vencimiento < (now() AT TIME ZONE 'America/La_Paz')::date)), 0) AS vencido,
              COALESCE(SUM(o.saldo_pendiente) FILTER (
                        WHERE o.estado IN ('PENDIENTE', 'PROGRAMADO',
                                            'PAGADO_PARCIAL')), 0)                    AS por_aportar,
              COUNT(*) FILTER (WHERE o.estado IN ('EN_MORA', 'VENCIDO'))::int         AS obligaciones_en_mora,
              COUNT(*) FILTER (WHERE o.estado IN ('PENDIENTE', 'PROGRAMADO',
                                                  'EN_MORA', 'VENCIDO',
                                                  'PAGADO_PARCIAL'))::int             AS obligaciones_abiertas,
              COALESCE(BOOL_OR(EXISTS (
                        SELECT 1 FROM aportes.pago p
                         WHERE p.obligacion_id = o.id
                           AND COALESCE((SELECT h.estado_nuevo FROM aportes.historial_estado_pago h
                                          WHERE h.pago_id = p.id ORDER BY h.fecha_hora DESC, h.id DESC LIMIT 1),
                                        p.estado) = 'EN_PROCESO')), FALSE)            AS pago_en_proceso,
              MAX(o.moneda)                                                           AS moneda
              FROM aportes.obligacion_aporte o
             WHERE o.participante_id = ?
            """;

    public EstadoDePagos de(DSLContext dsl, UUID participanteId) {
        var fila = dsl.fetchOne(CONSULTA, participanteId);
        if (fila == null) {
            return EstadoDePagos.sinObligaciones();
        }
        String moneda = fila.get("moneda", String.class);
        return new EstadoDePagos(
                fila.get("obligaciones_en_mora", Integer.class) == 0,
                fila.get("total_aportado", BigDecimal.class),
                fila.get("deuda_vigente", BigDecimal.class),
                fila.get("vencido", BigDecimal.class),
                fila.get("por_aportar", BigDecimal.class),
                fila.get("obligaciones_abiertas", Integer.class),
                fila.get("pago_en_proceso", Boolean.class),
                moneda == null ? "BOB" : moneda);
    }

    /** Lo mismo que {@link #de}, sumado sobre varias participaciones de una vez, y sin mezclar monedas. */
    public java.util.List<Compromiso> compromisos(DSLContext dsl, java.util.List<UUID> participantes) {
        return dsl.resultQuery(
                        """
                        SELECT o.moneda,
                               COALESCE(SUM(o.saldo_pendiente) FILTER (
                                 WHERE o.estado IN ('EN_MORA', 'VENCIDO')), 0)                          AS deuda_vigente,
                               COALESCE(SUM(o.saldo_pendiente) FILTER (
                                 WHERE o.estado IN ('PENDIENTE', 'PROGRAMADO', 'PAGADO_PARCIAL')), 0)   AS por_aportar,
                               COUNT(*) FILTER (WHERE o.estado IN ('PENDIENTE', 'PROGRAMADO',
                                                                   'EN_MORA', 'VENCIDO',
                                                                   'PAGADO_PARCIAL'))::int              AS abiertas
                          FROM aportes.obligacion_aporte o
                         WHERE o.participante_id = ANY(?::uuid[])
                         GROUP BY o.moneda
                         ORDER BY o.moneda
                        """,
                        (Object) participantes.toArray(UUID[]::new))
                .fetch(f -> new Compromiso(
                        f.get("moneda", String.class),
                        f.get("deuda_vigente", BigDecimal.class),
                        f.get("por_aportar", BigDecimal.class),
                        f.get("abiertas", Integer.class)));
    }

    /** Cuantos participantes de un grupo estan en mora. Lo pregunta CU-68 al postular. */
    public int morososDelGrupo(DSLContext dsl, UUID grupoId) {
        var fila = dsl.fetchOne(
                """
                SELECT COUNT(DISTINCT o.participante_id)::int AS morosos
                  FROM aportes.obligacion_aporte o
                 WHERE o.grupo_id = ? AND o.estado IN ('EN_MORA', 'VENCIDO')
                """,
                grupoId);
        return fila == null ? 0 : fila.get("morosos", Integer.class);
    }

    /** El periodo de alguna obligacion del participante: con el se pregunta a grupos de quien es. */
    public java.util.Optional<UUID> unPeriodoDe(DSLContext dsl, UUID participanteId) {
        return dsl.resultQuery(
                        """
                        SELECT o.periodo_id FROM aportes.obligacion_aporte o
                         WHERE o.participante_id = ?
                         ORDER BY o.periodo_id
                         LIMIT 1
                        """,
                        participanteId)
                .fetchOptional(r -> r.get(0, UUID.class));
    }
}
