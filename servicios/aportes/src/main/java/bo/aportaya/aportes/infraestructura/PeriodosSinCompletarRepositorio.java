package bo.aportaya.aportes.infraestructura;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/** Los periodos cuya cuota ya vencio y que siguen sin completar su recaudo. Solo lectura. */
@Component
public class PeriodosSinCompletarRepositorio {

    /** La marca de «este periodo ya se aviso», en {@code aportes.evento_consumido} con {@code id_evento = periodoId}. */
    public static final String MARCA = "aportes.periodo_sin_completar.emitido";

    public record PeriodoSinCompletar(UUID periodoId, UUID grupoId) {}

    /**
     * Los que todavia no se avisaron, en orden estable. Si alguien esta pagando ahora (una orden QR abierta y vigente sobre
     * una cuota impaga), el periodo no entra: la corrida siguiente vuelve a mirarlo.
     */
    public List<PeriodoSinCompletar> porAvisar(DSLContext dsl, LocalDate hoy, OffsetDateTime ahora, int tanda) {
        return dsl.fetch(
                        """
                        SELECT q.periodo_id, q.grupo_id
                          FROM (SELECT o.periodo_id, o.grupo_id, o.fecha_vencimiento,
                                       EXISTS (SELECT 1 FROM aportes.orden_cobro c
                                                WHERE c.obligacion_id = o.id
                                                  AND c.estado IN ('GENERADA', 'ENTREGADA', 'ESCANEADA')
                                                  AND c.expira_en > CAST(? AS timestamptz)) AS pagando
                                  FROM aportes.obligacion_aporte o
                                 WHERE o.tipo = 'APORTE_PERIODICO'
                                   AND o.estado IN ('PENDIENTE', 'PAGADO_PARCIAL', 'EN_MORA', 'VENCIDO')
                                   AND o.saldo_pendiente > 0
                                   AND o.fecha_vencimiento < CAST(? AS date)
                                   AND NOT EXISTS (SELECT 1 FROM aportes.evento_consumido m
                                                    WHERE m.id_evento = o.periodo_id AND m.consumidor = ?)) q
                         GROUP BY q.periodo_id, q.grupo_id
                        HAVING NOT bool_or(q.pagando)
                         ORDER BY min(q.fecha_vencimiento), q.periodo_id
                         LIMIT ?
                        """,
                        ahora,
                        hoy,
                        MARCA,
                        tanda)
                .map(f -> new PeriodoSinCompletar(f.get("periodo_id", UUID.class), f.get("grupo_id", UUID.class)));
    }
}
