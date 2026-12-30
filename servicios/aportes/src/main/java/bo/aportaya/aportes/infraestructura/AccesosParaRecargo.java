package bo.aportaya.aportes.infraestructura;

import bo.aportaya.aportes.dominio.CambioDeAcceso;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.jooq.DSLContext;

/** R-GRP-26 · cuando una persona no pudo entrar completa a su cuenta. Vale el cambio mas nuevo por {@code desde}. */
public final class AccesosParaRecargo {

    /** Marca por recargo anulado por una suspension avisada tarde: esa cuota puede volver a recibir recargo. */
    public static final String ANULADO_POR_SUSPENSION = "aportes.recargo-anulado-por-suspension";

    /**
     * Los recargos todavia sin pagar creados en el tramo de esa suspension: desde su dia hasta el dia en que volvio, los dos
     * inclusive (vencen el dia siguiente al que se crean). El tramo lo cierra el primer COMPLETO posterior; sin el, sigue
     * abierto. Los creados despues de volver son legitimos.
     */
    public List<UUID> recargosDelTramo(DSLContext dsl, UUID usuarioId, OffsetDateTime suspendidaDesde) {
        return dsl.fetch(
                        """
                        WITH tramo AS (
                          SELECT (?::timestamptz AT TIME ZONE 'America/La_Paz')::date AS inicio,
                                 (min(desde) AT TIME ZONE 'America/La_Paz')::date AS fin
                            FROM aportes.acceso_para_recargo
                           WHERE usuario_id = ? AND acceso = 'COMPLETO' AND desde > ?::timestamptz)
                        SELECT o.id FROM aportes.obligacion_aporte o, tramo t
                         WHERE o.tipo = 'RECARGO_MORA' AND o.fecha_vencimiento > t.inicio
                           AND (t.fin IS NULL OR o.fecha_vencimiento <= t.fin + 1)
                           AND o.estado IN ('PENDIENTE', 'PAGADO_PARCIAL', 'VENCIDO', 'EN_MORA')
                         ORDER BY o.id
                        """,
                        suspendidaDesde,
                        usuarioId,
                        suspendidaDesde)
                .map(f -> f.get(0, UUID.class));
    }

    /** Los recargos que una suspension anulo y que siguen anulados, sin otro recargo vivo de la misma cuota. */
    public List<Anulado> anuladosPorSuspension(DSLContext dsl) {
        return dsl.fetch(
                        """
                        SELECT r.id, r.fecha_vencimiento FROM aportes.obligacion_aporte r
                          JOIN aportes.evento_consumido s ON s.id_evento = r.id AND s.consumidor = ?
                         WHERE r.estado = 'ANULADO'
                           AND NOT EXISTS (SELECT 1 FROM aportes.obligacion_aporte v
                                            WHERE v.obligacion_origen_id = r.obligacion_origen_id
                                              AND v.tipo = 'RECARGO_MORA' AND v.estado <> 'ANULADO')
                         ORDER BY r.id
                        """,
                        ANULADO_POR_SUSPENSION)
                .map(f -> new Anulado(f.get(0, UUID.class), f.get(1, LocalDate.class)));
    }

    public boolean reponer(DSLContext dsl, UUID recargoId) {
        return dsl.execute(
                        """
                        UPDATE aportes.obligacion_aporte SET estado = 'PENDIENTE', version = version + 1
                         WHERE id = ? AND estado = 'ANULADO'
                        """,
                        recargoId)
                == 1;
    }

    public record Anulado(UUID id, LocalDate vence) {}

    public boolean registrar(DSLContext dsl, CambioDeAcceso c, OffsetDateTime ahora) {
        return dsl.execute(
                        """
                        INSERT INTO aportes.acceso_para_recargo (usuario_id, acceso, desde, evento_id, registrada_en)
                        VALUES (?, ?, ?::timestamptz, ?, ?::timestamptz) ON CONFLICT DO NOTHING
                        """,
                        c.usuarioId(),
                        c.acceso().name(),
                        c.desde(),
                        c.eventoId(),
                        ahora)
                == 1;
    }

    /** Si hoy la persona no puede usar su cuenta completa. Sin noticias de identidad, si puede. */
    public boolean frenado(DSLContext dsl, UUID usuarioId) {
        return dsl.fetchOptional(
                        """
                        SELECT acceso FROM aportes.acceso_para_recargo
                         WHERE usuario_id = ? ORDER BY desde DESC, registrada_en DESC LIMIT 1
                        """,
                        usuarioId)
                .map(f -> !"COMPLETO".equals(f.get("acceso", String.class)))
                .orElse(false);
    }

    /**
     * Cuantos dias de {@code (despuesDe, hasta]}, en hora de Bolivia, tuvieron algun momento sin acceso completo. El dia en
     * que se suspende y el dia en que vuelve cuentan como frenados: la duda es de la persona.
     */
    public int diasFrenados(DSLContext dsl, UUID usuarioId, LocalDate despuesDe, LocalDate hasta) {
        return dsl.fetchOne(
                        """
                        WITH tramos AS (
                          SELECT acceso, (desde AT TIME ZONE 'America/La_Paz')::date AS inicio,
                                 (lead(desde) OVER (ORDER BY desde, registrada_en) AT TIME ZONE 'America/La_Paz')::date AS fin
                            FROM aportes.acceso_para_recargo WHERE usuario_id = ?)
                        SELECT count(*)::int
                          FROM generate_series(?::date + 1, ?::date, interval '1 day') AS d(dia)
                         WHERE EXISTS (SELECT 1 FROM tramos t WHERE t.acceso <> 'COMPLETO'
                                          AND t.inicio <= d.dia::date AND (t.fin IS NULL OR t.fin >= d.dia::date))
                        """,
                        usuarioId,
                        despuesDe,
                        hasta)
                .get(0, Integer.class);
    }
}
