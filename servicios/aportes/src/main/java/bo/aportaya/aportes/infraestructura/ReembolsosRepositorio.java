package bo.aportaya.aportes.infraestructura;

import bo.aportaya.aportes.dominio.ReembolsoPedido;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Component;

/** CU-19 · todos los reembolsos y en que quedaron, del mas nuevo al mas viejo. Solo lee. */
@Component
public class ReembolsosRepositorio {

    /** El reembolso es append-only: manda el ultimo paso; la confirmacion del libro no borra a quien aprobo. SQL-SEGURO: literal, sin entrada interpolada. */
    private static final String PAGINA =
            """
            WITH vigentes AS (
              SELECT r.id, r.pago_id, r.motivo, r.monto, r.solicitado_por, r.fecha_solicitud,
                     COALESCE(h.estado_nuevo, r.estado) AS estado,
                     CASE WHEN h.id IS NULL THEN r.aprobado_por
                          WHEN h.estado_nuevo = 'EJECUTADO' THEN COALESCE(h.ejecutado_por,
                               (SELECT a.ejecutado_por FROM aportes.historial_estado_reembolso a
                                 WHERE a.reembolso_id = r.id AND a.estado_nuevo = 'APROBADO'), r.aprobado_por)
                          ELSE h.ejecutado_por END AS resuelto_por,
                     CASE WHEN h.id IS NULL THEN r.fecha_ejecucion ELSE h.fecha_hora END AS resuelto_en,
                     h.motivo AS motivo_del_paso
                FROM aportes.reembolso r
                LEFT JOIN LATERAL (SELECT * FROM aportes.historial_estado_reembolso x WHERE x.reembolso_id = r.id
                                    ORDER BY x.fecha_hora DESC, x.id DESC LIMIT 1) h ON TRUE)
            SELECT v.*, p.moneda, p.obligacion_id, p.canal
              FROM vigentes v JOIN aportes.pago p ON p.id = v.pago_id
             WHERE (?::varchar IS NULL OR v.estado = ?::varchar)
               AND (?::timestamptz IS NULL OR (v.fecha_solicitud, v.id) < (?::timestamptz, ?::uuid))
             ORDER BY v.fecha_solicitud DESC, v.id DESC
             LIMIT ?""";

    public List<ReembolsoPedido> pagina(
            DSLContext dsl, String estado, OffsetDateTime antesDe, UUID antesDeId, int limite) {
        return dsl.fetch(PAGINA, estado, estado, antesDe, antesDe, antesDeId, limite)
                .map(ReembolsosRepositorio::reembolso);
    }

    private static ReembolsoPedido reembolso(Record r) {
        String estado = r.get("estado", String.class);
        return new ReembolsoPedido(
                r.get("id", UUID.class),
                r.get("pago_id", UUID.class),
                r.get("obligacion_id", UUID.class),
                r.get("motivo", String.class),
                Dinero.de(
                        r.get("monto", BigDecimal.class),
                        Moneda.valueOf(r.get("moneda", String.class).trim())),
                estado,
                r.get("solicitado_por", UUID.class),
                r.get("fecha_solicitud", OffsetDateTime.class),
                Optional.ofNullable(r.get("resuelto_por", UUID.class)),
                Optional.ofNullable(r.get("resuelto_en", OffsetDateTime.class)),
                Optional.ofNullable(r.get("motivo_del_paso", String.class)).filter(m -> "RECHAZADO".equals(estado)),
                r.get("canal", String.class));
    }
}
