package bo.aportaya.aportes.infraestructura;

import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.jooq.Result;
import org.springframework.stereotype.Component;

/**
 * P-16 · la escritura de la mora de cuotas vencidas sobre {@code aportes.obligacion_aporte}. Separada de
 * {@link ObligacionRepositorio} (que ya llegaba al limite del barrido de tamano). Dos disparadores, la misma transicion:
 * la apertura de un periodo ({@link #pasarAMoraLasVencidas}) y el vencimiento diario de la gracia
 * ({@link #pasarAMoraPorVencimiento}, R19-01).
 *
 * <p><b>La precondicion va en la escritura</b>: el {@code UPDATE} solo toca filas que siguen {@code PENDIENTE} o
 * {@code PAGADO_PARCIAL} con saldo y la gracia vencida ({@code fecha_fin_gracia < hoy}, la misma definicion que CU-14 y
 * {@link ObligacionRepositorio#vencidasSinRecargo}). Un reintento, otra corrida o un disparador concurrente no devuelve
 * nada: la fila ya esta {@code EN_MORA}. Los candados se toman en orden de {@code id} y con {@code FOR NO KEY UPDATE}
 * (R19-03): solo cambian {@code estado} y {@code version}, y un candado mas fuerte chocaba con el {@code KEY SHARE} que
 * toma el {@code INSERT} del recargo por la FK {@code obligacion_origen_id} (deadlock reproducido por REV-19). No toca
 * importes.
 */
@Component
public class MoraAlAbrirRepositorio {

    private static final String CANDIDATAS =
            """
               AND o.tipo = 'APORTE_PERIODICO'
               AND o.estado IN ('PENDIENTE', 'PAGADO_PARCIAL')
               AND o.fecha_fin_gracia < ?
               AND o.saldo_pendiente > 0
             ORDER BY o.id
               FOR NO KEY UPDATE)
            UPDATE aportes.obligacion_aporte o
               SET estado = 'EN_MORA', version = o.version + 1
              FROM objetivo
             WHERE o.id = objetivo.id
               AND o.estado IN ('PENDIENTE', 'PAGADO_PARCIAL')
               AND o.fecha_fin_gracia < ?
               AND o.saldo_pendiente > 0
            RETURNING o.id, o.grupo_id, o.periodo_id, o.cupo_id, o.participante_id, o.saldo_pendiente, o.moneda,
                      o.fecha_fin_gracia
            """;

    /**
     * Al abrir el periodo {@code periodoAbiertoId}: las cuotas de periodos ANTERIORES del mismo grupo (vencimiento antes de
     * {@code vencimientoDelAbierto}) con la gracia vencida y todavia impagas pasan a {@code EN_MORA}.
     */
    public List<PasadaAMora> pasarAMoraLasVencidas(
            DSLContext dsl, UUID grupoId, UUID periodoAbiertoId, LocalDate vencimientoDelAbierto, LocalDate hoy) {
        return leer(dsl.fetch(
                """
                WITH objetivo AS (
                    SELECT o.id FROM aportes.obligacion_aporte o
                     WHERE o.grupo_id = ?
                       AND o.periodo_id <> ?
                       AND o.fecha_vencimiento < ?
                """
                        + CANDIDATAS,
                grupoId,
                periodoAbiertoId,
                vencimientoDelAbierto,
                hoy,
                hoy));
    }

    /**
     * R19-01 · el disparador real: TODAS las cuotas con la gracia vencida y todavia impagas pasan a {@code EN_MORA}, sin
     * esperar a que se abra otro periodo (la del ultimo periodo tambien). Lo corre el trabajo diario con contexto de
     * sistema.
     */
    public List<PasadaAMora> pasarAMoraPorVencimiento(DSLContext dsl, LocalDate hoy) {
        return leer(dsl.fetch(
                """
                WITH objetivo AS (
                    SELECT o.id FROM aportes.obligacion_aporte o
                     WHERE TRUE
                """
                        + CANDIDATAS,
                hoy,
                hoy));
    }

    private static List<PasadaAMora> leer(Result<Record> filas) {
        return filas.map(f -> new PasadaAMora(
                f.get("id", UUID.class),
                f.get("grupo_id", UUID.class),
                f.get("periodo_id", UUID.class),
                f.get("cupo_id", UUID.class),
                f.get("participante_id", UUID.class),
                Dinero.de(
                        f.get("saldo_pendiente", BigDecimal.class).toPlainString(),
                        Moneda.valueOf(f.get("moneda", String.class).trim())),
                f.get("fecha_fin_gracia", LocalDate.class)));
    }

    /** Una cuota que acaba de pasar a {@code EN_MORA}: lo que necesita el rastro y el evento. */
    public record PasadaAMora(
            UUID obligacionId,
            UUID grupoId,
            UUID periodoId,
            UUID cupoId,
            UUID participanteId,
            Dinero saldoPendiente,
            LocalDate finDeGracia) {}
}
