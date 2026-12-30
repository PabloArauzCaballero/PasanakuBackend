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

    /** Los recargos todavia sin pagar creados desde ese dia (vencen el dia siguiente al que se crean). */
    public List<UUID> recargosCreadosDesde(DSLContext dsl, LocalDate dia) {
        return dsl.fetch(
                        """
                        SELECT id FROM aportes.obligacion_aporte
                         WHERE tipo = 'RECARGO_MORA' AND fecha_vencimiento > ?::date
                           AND estado IN ('PENDIENTE', 'PAGADO_PARCIAL', 'VENCIDO', 'EN_MORA')
                         ORDER BY id
                        """,
                        dia)
                .map(f -> f.get(0, UUID.class));
    }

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
