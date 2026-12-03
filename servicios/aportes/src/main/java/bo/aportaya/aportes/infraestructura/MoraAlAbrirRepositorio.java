package bo.aportaya.aportes.infraestructura;

import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * P-16 · la escritura de la mora al abrir un periodo, sobre {@code aportes.obligacion_aporte}. Separada de
 * {@link ObligacionRepositorio} (que ya llegaba al limite del barrido de tamano) y con un solo metodo: el {@code UPDATE}
 * que lleva la precondicion.
 */
@Component
public class MoraAlAbrirRepositorio {

    /**
     * P-16 · al abrir el periodo {@code periodoAbiertoId}, las cuotas de periodos ANTERIORES del mismo grupo (vencimiento
     * antes de {@code vencimientoDelAbierto}) con la gracia vencida ({@code fecha_fin_gracia < hoy}, la misma definicion que
     * CU-14 y {@link ObligacionRepositorio#vencidasSinRecargo}) y todavia impagas pasan a {@code EN_MORA}.
     *
     * <p><b>La precondicion va en la escritura</b>: el {@code UPDATE} solo toca filas que siguen {@code PENDIENTE} o
     * {@code PAGADO_PARCIAL} con saldo. Una segunda apertura, un reintento o una apertura concurrente no devuelve nada: la
     * fila ya esta {@code EN_MORA}. Los candados se toman en orden de {@code id} ({@code FOR UPDATE}), para que dos
     * aperturas a la vez no se bloqueen en cruz. No toca importes.
     */
    public List<PasadaAMora> pasarAMoraLasVencidas(
            DSLContext dsl, UUID grupoId, UUID periodoAbiertoId, LocalDate vencimientoDelAbierto, LocalDate hoy) {
        return dsl.fetch(
                        """
                        WITH objetivo AS (
                            SELECT o.id FROM aportes.obligacion_aporte o
                             WHERE o.grupo_id = ?
                               AND o.periodo_id <> ?
                               AND o.tipo = 'APORTE_PERIODICO'
                               AND o.estado IN ('PENDIENTE', 'PAGADO_PARCIAL')
                               AND o.fecha_vencimiento < ?
                               AND o.fecha_fin_gracia < ?
                               AND o.saldo_pendiente > 0
                             ORDER BY o.id
                               FOR UPDATE)
                        UPDATE aportes.obligacion_aporte o
                           SET estado = 'EN_MORA', version = o.version + 1
                          FROM objetivo
                         WHERE o.id = objetivo.id
                           AND o.estado IN ('PENDIENTE', 'PAGADO_PARCIAL')
                           AND o.fecha_fin_gracia < ?
                        RETURNING o.id, o.periodo_id, o.cupo_id, o.participante_id, o.saldo_pendiente, o.moneda,
                                  o.fecha_fin_gracia
                        """,
                        grupoId,
                        periodoAbiertoId,
                        vencimientoDelAbierto,
                        hoy,
                        hoy)
                .map(f -> new PasadaAMora(
                        f.get("id", UUID.class),
                        f.get("periodo_id", UUID.class),
                        f.get("cupo_id", UUID.class),
                        f.get("participante_id", UUID.class),
                        Dinero.de(
                                f.get("saldo_pendiente", BigDecimal.class).toPlainString(),
                                Moneda.valueOf(f.get("moneda", String.class).trim())),
                        f.get("fecha_fin_gracia", LocalDate.class)));
    }

    /** Una cuota que la apertura acaba de pasar a {@code EN_MORA}: lo que necesita el rastro y el evento. */
    public record PasadaAMora(
            UUID obligacionId,
            UUID periodoId,
            UUID cupoId,
            UUID participanteId,
            Dinero saldoPendiente,
            LocalDate finDeGracia) {}
}
