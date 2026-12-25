package bo.aportaya.aportes.infraestructura;

import bo.aportaya.plataforma.dominio.PeriodoDeTablero;
import bo.aportaya.plataforma.mensajeria.PersonasDetras;
import java.time.LocalDate;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Repository;

/**
 * ADR-098 · cuantas personas distintas hay detras de la mora y de lo cobrado tarde. Este servicio conoce participantes, y una
 * persona es uno por grupo: contarlos daria de mas. Quien es cada uno lo dice la orden de cobro, que solo se emite al titular
 * de la cuota (AP-CU21-06). Quien nunca emitio una no se cuenta: el error es ocultar de mas.
 */
@Repository
public class PersonasDeAportesRepositorio {

    /** Las de las obligaciones cuya gracia vencio en el periodo: el denominador de la tasa. */
    public PersonasDetras conObligacionExigible(DSLContext dsl, PeriodoDeTablero periodo, String moneda, int minimo) {
        return PersonasDetras.contar(
                dsl,
                periodo,
                minimo,
                DSL.resultQuery(
                        """
                        WITH quien AS (SELECT DISTINCT ON (o.participante_id) o.participante_id, c.usuario_pagador_id
                                         FROM aportes.orden_cobro c JOIN aportes.obligacion_aporte o ON o.id = c.obligacion_id
                                        WHERE c.usuario_pagador_id IS NOT NULL)
                        SELECT o.fecha_fin_gracia, q.usuario_pagador_id
                          FROM aportes.obligacion_aporte o JOIN quien q ON q.participante_id = o.participante_id
                         WHERE o.tipo = 'APORTE_PERIODICO' AND o.moneda = ? AND o.estado NOT IN ('ANULADO', 'EXONERADO')
                           AND o.fecha_fin_gracia BETWEEN ? AND ?
                        """,
                        moneda,
                        periodo.rango().inicio(),
                        periodo.rango().fin()));
    }

    /** Las que pagaron en el periodo una obligacion que ya estaba vencida. */
    public PersonasDetras quePagaronTarde(DSLContext dsl, PeriodoDeTablero periodo, String moneda, int minimo) {
        return PersonasDetras.contar(
                dsl,
                periodo,
                minimo,
                DSL.resultQuery(
                        """
                        WITH quien AS (SELECT DISTINCT ON (o.participante_id) o.participante_id, c.usuario_pagador_id
                                         FROM aportes.orden_cobro c JOIN aportes.obligacion_aporte o ON o.id = c.obligacion_id
                                        WHERE c.usuario_pagador_id IS NOT NULL),
                             pagos AS (SELECT (COALESCE(p.fecha_hora_acreditacion, p.fecha_hora_pago)
                                                AT TIME ZONE 'America/La_Paz')::date AS dia, o.participante_id, o.fecha_fin_gracia
                                         FROM aportes.pago p JOIN aportes.obligacion_aporte o ON o.id = p.obligacion_id
                                        WHERE COALESCE((SELECT h.estado_nuevo FROM aportes.historial_estado_pago h
                                                         WHERE h.pago_id = p.id ORDER BY h.fecha_hora DESC, h.id DESC LIMIT 1),
                                                       p.estado) = 'ACREDITADO'
                                          AND p.moneda = ? AND o.tipo = 'APORTE_PERIODICO')
                        SELECT p.dia, q.usuario_pagador_id FROM pagos p JOIN quien q ON q.participante_id = p.participante_id
                         WHERE p.dia BETWEEN ? AND ? AND p.dia > p.fecha_fin_gracia
                        """,
                        moneda,
                        periodo.rango().inicio(),
                        periodo.rango().fin()));
    }

    /** Un saldo: las que entraron en mora o pagaron tarde en el periodo, y como tope las que deben hoy. */
    public PersonasDetras delDineroEnMora(
            DSLContext dsl, PeriodoDeTablero periodo, LocalDate hoy, String moneda, int minimo) {
        LocalDate desde = periodo.rango().inicio();
        LocalDate hasta = periodo.rango().fin();
        PersonasDetras loMovieron = PersonasDetras.contar(
                dsl,
                periodo,
                minimo,
                DSL.resultQuery(
                        """
                        WITH quien AS (SELECT DISTINCT ON (o.participante_id) o.participante_id, c.usuario_pagador_id
                                         FROM aportes.orden_cobro c JOIN aportes.obligacion_aporte o ON o.id = c.obligacion_id
                                        WHERE c.usuario_pagador_id IS NOT NULL)
                        SELECT o.fecha_fin_gracia + 1, q.usuario_pagador_id
                          FROM aportes.obligacion_aporte o JOIN quien q ON q.participante_id = o.participante_id
                         WHERE o.tipo = 'APORTE_PERIODICO' AND o.moneda = ? AND o.fecha_fin_gracia + 1 BETWEEN ? AND ?
                           AND (o.fecha_pago_efectivo IS NULL
                                OR (o.fecha_pago_efectivo AT TIME ZONE 'America/La_Paz')::date > o.fecha_fin_gracia)
                        UNION ALL
                        SELECT (o.fecha_pago_efectivo AT TIME ZONE 'America/La_Paz')::date, q.usuario_pagador_id
                          FROM aportes.obligacion_aporte o JOIN quien q ON q.participante_id = o.participante_id
                         WHERE o.tipo = 'APORTE_PERIODICO' AND o.moneda = ?
                           AND (o.fecha_pago_efectivo AT TIME ZONE 'America/La_Paz')::date BETWEEN ? AND ?
                           AND (o.fecha_pago_efectivo AT TIME ZONE 'America/La_Paz')::date > o.fecha_fin_gracia
                        """,
                        moneda,
                        desde,
                        hasta,
                        moneda,
                        desde,
                        hasta));
        long deben = dsl.fetchSingle(
                        """
                        SELECT count(DISTINCT c.usuario_pagador_id)
                          FROM aportes.obligacion_aporte o
                          JOIN aportes.obligacion_aporte suya ON suya.participante_id = o.participante_id
                          JOIN aportes.orden_cobro c ON c.obligacion_id = suya.id
                         WHERE o.tipo = 'APORTE_PERIODICO' AND o.moneda = ? AND o.saldo_pendiente > 0
                           AND o.fecha_fin_gracia < ?
                           AND o.estado NOT IN ('ANULADO', 'EXONERADO', 'CONDONADO', 'PAGADO', 'CUBIERTO_POR_GARANTIA')
                        """,
                        moneda,
                        hoy)
                .get(0, Long.class);
        return PersonasDetras.deSaldo(loMovieron, deben);
    }
}
