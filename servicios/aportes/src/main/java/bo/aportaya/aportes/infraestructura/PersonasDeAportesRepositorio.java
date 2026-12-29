package bo.aportaya.aportes.infraestructura;

import bo.aportaya.plataforma.mensajeria.PersonasDetras;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Repository;

/**
 * ADR-098 · cuantas personas distintas hay detras de la mora y de lo cobrado tarde. Este servicio conoce participantes, y una
 * persona es uno por grupo: contarlos daria de mas. Quien es cada uno lo dice {@code grupos} al abrir el periodo; de las cuotas
 * de antes, la orden de cobro, que solo se emite al titular (AP-CU21-06). A quien no se puede identificar no se lo cuenta: el
 * error es ocultar de mas.
 */
@Repository
public class PersonasDeAportesRepositorio {

    private static final String QUIEN =
            """
            WITH quien AS (SELECT DISTINCT ON (v.participante_id) v.participante_id, v.usuario_id
                             FROM (SELECT participante_id, titular_usuario_id AS usuario_id, 1 AS orden FROM aportes.obligacion_aporte
                                    WHERE titular_usuario_id IS NOT NULL
                                   UNION ALL
                                   SELECT o.participante_id, c.usuario_pagador_id, 2
                                     FROM aportes.orden_cobro c JOIN aportes.obligacion_aporte o ON o.id = c.obligacion_id
                                    WHERE c.usuario_pagador_id IS NOT NULL) v
                            ORDER BY v.participante_id, v.orden)
            """;

    /** La misma regla de {@code QUIEN}, mirando solo las cuotas de UN participante: se llama una vez por recargo. */
    private static final String QUIEN_DE_LA_CUOTA =
            """
            SELECT v.usuario_id
              FROM (SELECT participante_id FROM aportes.obligacion_aporte WHERE id = ?) la
              CROSS JOIN LATERAL (
                   (SELECT o.titular_usuario_id AS usuario_id, 1 AS orden FROM aportes.obligacion_aporte o
                     WHERE o.participante_id = la.participante_id AND o.titular_usuario_id IS NOT NULL LIMIT 1)
                   UNION ALL
                   (SELECT c.usuario_pagador_id, 2 FROM aportes.obligacion_aporte o
                      JOIN aportes.orden_cobro c ON c.obligacion_id = o.id
                     WHERE o.participante_id = la.participante_id AND c.usuario_pagador_id IS NOT NULL LIMIT 1)) v
             ORDER BY v.orden LIMIT 1
            """;

    /** De quien es una cuota. Vacio si no se pudo identificar: a esa no se le avisa, no se adivina. */
    public Optional<UUID> deLaCuota(DSLContext dsl, UUID obligacionId) {
        return dsl.resultQuery(QUIEN_DE_LA_CUOTA, obligacionId).fetchOptional(0, UUID.class);
    }

    /** En la tasa de mora: las que no pagaron a tiempo, y como tope las que tenian algo que pagar. */
    public PersonasDetras deLaTasaDeMora(DSLContext dsl, LocalDate desde, LocalDate hasta) {
        PersonasDetras debian = contar(
                dsl,
                """
                SELECT q.usuario_id FROM aportes.obligacion_aporte o JOIN quien q ON q.participante_id = o.participante_id
                 WHERE o.tipo = 'APORTE_PERIODICO' AND o.estado NOT IN ('ANULADO', 'EXONERADO')
                   AND o.fecha_fin_gracia BETWEEN ? AND ?
                """,
                desde,
                hasta);
        PersonasDetras noPagaron = contar(
                dsl,
                """
                SELECT q.usuario_id FROM aportes.obligacion_aporte o JOIN quien q ON q.participante_id = o.participante_id
                 WHERE o.tipo = 'APORTE_PERIODICO' AND o.estado NOT IN ('ANULADO', 'EXONERADO')
                   AND o.fecha_fin_gracia BETWEEN ? AND ?
                   AND (o.fecha_pago_efectivo IS NULL
                        OR (o.fecha_pago_efectivo AT TIME ZONE 'America/La_Paz')::date > o.fecha_fin_gracia)
                """,
                desde,
                hasta);
        return PersonasDetras.deTasa(noPagaron, debian);
    }

    /** Las que pagaron en el periodo una obligacion ya vencida, sin los pagos que se reversaron dentro de el. */
    public PersonasDetras quePagaronTarde(DSLContext dsl, LocalDate desde, LocalDate hasta, String moneda) {
        return deImportes(
                dsl,
                """
                SELECT q.usuario_id, p.monto
                  FROM aportes.pago p JOIN aportes.obligacion_aporte o ON o.id = p.obligacion_id AND o.tipo = 'APORTE_PERIODICO'
                  LEFT JOIN quien q ON q.participante_id = o.participante_id
                 WHERE p.moneda = ?
                   AND (COALESCE(p.fecha_hora_acreditacion, p.fecha_hora_pago) AT TIME ZONE 'America/La_Paz')::date
                       > o.fecha_fin_gracia
                   AND (COALESCE(p.fecha_hora_acreditacion, p.fecha_hora_pago) AT TIME ZONE 'America/La_Paz')::date
                       BETWEEN ? AND ?
                   AND (p.estado = 'ACREDITADO' OR EXISTS (SELECT 1 FROM aportes.historial_estado_pago h
                                                            WHERE h.pago_id = p.id AND h.estado_nuevo = 'ACREDITADO'))
                   AND NOT EXISTS (SELECT 1 FROM aportes.historial_estado_pago h
                                    WHERE h.pago_id = p.id AND h.estado_nuevo IN ('REVERSADO', 'ANULADO')
                                      AND (h.fecha_hora AT TIME ZONE 'America/La_Paz')::date <= ?)
                """,
                moneda,
                desde,
                hasta,
                hasta);
    }

    /**
     * Un saldo: las que entraron en el periodo y todavia deben, y para el margen tambien todas las que deben. El corte es el de
     * {@code dineroEnMora}: la gracia que vence el ultimo dia del mes ya esta en el saldo de ESE mes, y contarla en el siguiente
     * taparia a la unica que entro despues.
     */
    public PersonasDetras delDineroEnMora(DSLContext dsl, LocalDate desde, LocalDate hasta, String moneda) {
        return PersonasDetras.deUnSaldo(deben(dsl, desde, hasta, moneda), deben(dsl, LocalDate.EPOCH, hasta, moneda));
    }

    private static PersonasDetras deben(DSLContext dsl, LocalDate desde, LocalDate hasta, String moneda) {
        return deImportes(
                dsl,
                """
                SELECT q.usuario_id, o.saldo_pendiente FROM aportes.obligacion_aporte o
                  LEFT JOIN quien q ON q.participante_id = o.participante_id
                 WHERE o.tipo = 'APORTE_PERIODICO' AND o.moneda = ? AND o.saldo_pendiente > 0
                   AND o.fecha_fin_gracia BETWEEN ? AND ?
                   AND o.estado NOT IN ('ANULADO', 'EXONERADO', 'CONDONADO', 'PAGADO', 'CUBIERTO_POR_GARANTIA')
                """,
                moneda,
                desde,
                hasta);
    }

    private static PersonasDetras deImportes(DSLContext dsl, String cuales, Object... valores) {
        return PersonasDetras.deImportes(dsl, DSL.resultQuery("{0} {1}", DSL.sql(QUIEN), DSL.sql(cuales, valores)));
    }

    private static PersonasDetras contar(DSLContext dsl, String cuales, Object... valores) {
        return PersonasDetras.contar(dsl, DSL.resultQuery("{0} {1}", DSL.sql(QUIEN), DSL.sql(cuales, valores)));
    }
}
