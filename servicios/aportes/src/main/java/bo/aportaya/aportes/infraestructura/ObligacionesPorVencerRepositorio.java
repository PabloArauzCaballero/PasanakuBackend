package bo.aportaya.aportes.infraestructura;

import bo.aportaya.aportes.dominio.ObligacionPorVencer;
import bo.aportaya.aportes.dominio.ObligacionPorVencer.Cursor;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/** Las obligaciones que todavia se deben, por fecha de vencimiento, para recordarlas. Solo identificadores e importes. */
@Component
public class ObligacionesPorVencerRepositorio {

    /** Quien ya mando a pagar, o cuya plata llego y no se aplico todavia, no debe recibir «paga». */
    private static final Condition SIN_PLATA_EN_CAMINO = DSL.condition( // SQL-SEGURO: texto fijo, sin ninguna entrada
            """
            NOT EXISTS (SELECT 1 FROM aportes.pago q WHERE q.obligacion_id = obligacion_aporte.id
                         AND q.estado = 'EN_PROCESO'
                         AND NOT EXISTS (SELECT 1 FROM aportes.historial_estado_pago h WHERE h.pago_id = q.id))
            AND NOT EXISTS (SELECT 1 FROM aportes.pago_sin_aplicar s
                             WHERE s.obligacion_id = obligacion_aporte.id AND s.estado = 'PENDIENTE')
            """);

    /**
     * Abiertas con saldo cuyo vencimiento cae en {@code [desde, hasta]}, por (vencimiento, id), despues del cursor. El
     * saldo sale de la columna generada {@code saldo_pendiente}.
     */
    public List<ObligacionPorVencer> entre(
            DSLContext dsl, LocalDate desde, LocalDate hasta, Optional<Cursor> despuesDe, int limite) {
        var vence = DSL.field("fecha_vencimiento", LocalDate.class);
        var id = DSL.field("id", UUID.class);
        var saldo = DSL.field("saldo_pendiente", BigDecimal.class);
        var condicion = vence.between(desde, hasta)
                .and(DSL.field("estado", String.class).in(ObligacionRepositorio.ESTADOS_ABIERTOS))
                .and(saldo.gt(BigDecimal.ZERO))
                .and(SIN_PLATA_EN_CAMINO);
        if (despuesDe.isPresent()) {
            condicion = condicion.and(DSL.row(vence, id)
                    .gt(despuesDe.get().vencimiento(), despuesDe.get().id()));
        }
        var grupo = DSL.field("grupo_id", UUID.class);
        var participante = DSL.field("participante_id", UUID.class);
        var moneda = DSL.field("moneda", String.class);
        return dsl.select(id, grupo, participante, saldo, moneda, vence)
                .from(DSL.table(DSL.name("aportes", "obligacion_aporte")))
                .where(condicion)
                .orderBy(vence.asc(), id.asc())
                .limit(limite)
                .fetch(f -> new ObligacionPorVencer(
                        f.get(id), f.get(grupo), f.get(participante), f.get(saldo), f.get(moneda), f.get(vence)));
    }
}
