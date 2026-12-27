package bo.aportaya.aportes.infraestructura;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/** Las cuotas de quien se retiro del grupo: cuales dejan de deberse y como quedan. */
@Component
public class CuotasDelRetiradoRepositorio {

    /** Las que vencen desde ese dia y siguen vivas, en orden estable: dos vueltas las bloquean igual. */
    public List<UUID> desde(DSLContext dsl, UUID participanteId, LocalDate dia) {
        return dsl.fetch(
                        """
                        SELECT id FROM aportes.obligacion_aporte
                         WHERE participante_id = ? AND tipo = 'APORTE_PERIODICO' AND fecha_vencimiento >= ?
                           AND estado IN ('PENDIENTE', 'PROGRAMADO', 'PAGADO_PARCIAL', 'REPROGRAMADO', 'VENCIDO', 'EN_MORA')
                         ORDER BY id
                        """,
                        participanteId,
                        dia)
                .map(f -> f.get(0, UUID.class));
    }

    /** Las anotadas con esa marca que siguen vivas y ya no tienen un pago esperando el debito. */
    public List<UUID> porAnular(DSLContext dsl, String marca, int limite) {
        return dsl.fetch(
                        """
                        SELECT o.id FROM aportes.obligacion_aporte o
                          JOIN aportes.evento_consumido e ON e.id_evento = o.id AND e.consumidor = ?
                         WHERE o.estado IN ('PENDIENTE', 'PROGRAMADO', 'PAGADO_PARCIAL', 'REPROGRAMADO', 'VENCIDO', 'EN_MORA')
                        """
                                + PagoEnProcesoRepositorio.SIN_PAGO_EN_PROCESO + " ORDER BY o.id LIMIT ?",
                        marca,
                        limite)
                .map(f -> f.get(0, UUID.class));
    }

    public boolean seRetiro(DSLContext dsl, UUID obligacionId, String marca) {
        return dsl.fetchOne(
                        """
                        SELECT EXISTS (SELECT 1 FROM aportes.obligacion_aporte o
                                         JOIN aportes.evento_consumido e ON e.id_evento = o.participante_id AND e.consumidor = ?
                                        WHERE o.id = ? AND o.tipo = 'APORTE_PERIODICO')
                        """,
                        marca,
                        obligacionId)
                .get(0, Boolean.class);
    }

    /** Las de ese periodo que nacieron a nombre de quien ya se habia retirado: el aviso de la apertura llego despues. */
    public List<UUID> nacidasTarde(DSLContext dsl, UUID periodoId, Collection<UUID> participantes, String marca) {
        return dsl.select(DSL.field("o.id", UUID.class))
                .from("aportes.obligacion_aporte o")
                .where("o.periodo_id = ? AND o.tipo = 'APORTE_PERIODICO' AND o.estado = 'PENDIENTE'", periodoId)
                .and(DSL.field("o.participante_id", UUID.class).in(participantes))
                .and(
                        "EXISTS (SELECT 1 FROM aportes.evento_consumido e WHERE e.consumidor = ? AND e.id_evento = o.participante_id)",
                        marca)
                .orderBy(DSL.field("o.id"))
                .fetch(0, UUID.class);
    }

    /**
     * Deja de deberse. Sin nada pagado queda {@code ANULADO}. Con una parte pagada, la cuota se achica a esa parte y queda
     * {@code PAGADO}: esa plata entro al pozo y tiene que seguir contando en el recaudo.
     */
    public boolean anular(DSLContext dsl, UUID obligacionId) {
        return dsl.execute(
                        """
                        UPDATE aportes.obligacion_aporte
                           SET estado = CASE WHEN monto_pagado > 0 THEN 'PAGADO' ELSE 'ANULADO' END,
                               monto_esperado = CASE WHEN monto_pagado > 0 THEN monto_pagado ELSE monto_esperado END,
                               version = version + 1
                         WHERE id = ? AND monto_pagado < monto_esperado
                           AND estado NOT IN ('PAGADO', 'ANULADO', 'CONDONADO', 'EXONERADO', 'CUBIERTO_POR_GARANTIA')
                        """,
                        obligacionId)
                == 1;
    }
}
