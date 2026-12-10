package bo.aportaya.aportes.infraestructura;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * H3.S7.M3 · la puntualidad de las cuotas periodicas de un grupo, para «Grupo perfecto» de {@code transparencia}. Solo
 * lee {@code obligacion_aporte} de este esquema; nunca devuelve importes.
 *
 * <p>Supuestos (a confirmar con Pablo): una cuota es PUNTUAL si esta {@code PAGADO} y su pago efectivo cae, en hora de
 * Bolivia, en o antes de {@code fecha_vencimiento} (la fecha de liquidacion ya corrida al siguiente dia habil, que es la
 * que el participante ve); el periodo de gracia no cuenta como puntual. Las {@code ANULADO} no existen para este efecto.
 */
@Component
public class PuntualidadRepositorio {

    /** Las cuotas que ya no esperan nada: pagadas, condonadas, exoneradas o cubiertas por el fondo. */
    static final String RESUELTAS = "'PAGADO', 'CONDONADO', 'EXONERADO', 'CUBIERTO_POR_GARANTIA'";

    public record Cuota(
            UUID participanteId, UUID obligacionId, LocalDate vencimiento, boolean puntual, boolean resuelta) {}

    /** Ordenado por participante y vencimiento (y id): la salida es determinista. */
    public List<Cuota> cuotasDelGrupo(DSLContext dsl, UUID grupoId) {
        return dsl.fetch(
                        """
                        SELECT o.participante_id, o.id, o.fecha_vencimiento,
                               (o.estado = 'PAGADO' AND o.fecha_pago_efectivo IS NOT NULL
                                AND (o.fecha_pago_efectivo AT TIME ZONE 'America/La_Paz')::date <= o.fecha_vencimiento)
                                   AS puntual,
                               (o.estado IN (%s)) AS resuelta
                          FROM aportes.obligacion_aporte o
                         WHERE o.grupo_id = ? AND o.tipo = 'APORTE_PERIODICO' AND o.estado <> 'ANULADO'
                         ORDER BY o.participante_id, o.fecha_vencimiento, o.id
                        """
                                .formatted(RESUELTAS),
                        grupoId)
                .map(f -> new Cuota(
                        f.get("participante_id", UUID.class),
                        f.get("id", UUID.class),
                        f.get("fecha_vencimiento", LocalDate.class),
                        Boolean.TRUE.equals(f.get("puntual", Boolean.class)),
                        Boolean.TRUE.equals(f.get("resuelta", Boolean.class))));
    }
}
