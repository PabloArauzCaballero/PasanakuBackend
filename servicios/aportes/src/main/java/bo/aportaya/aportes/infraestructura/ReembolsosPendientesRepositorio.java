package bo.aportaya.aportes.infraestructura;

import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * CU-19 · los reembolsos que esperan a otra persona, de la mas vieja a la mas nueva. Solo lee. El reembolso es append-only: su
 * estado es el ultimo de su historial.
 */
@Component
public class ReembolsosPendientesRepositorio {

    /** SQL-SEGURO: literal de texto, sin entrada interpolada. */
    private static final String PAGINA =
            """
            SELECT r.id, r.pago_id, r.motivo, r.monto, p.moneda, p.monto AS monto_del_pago, r.solicitado_por, r.fecha_solicitud
              FROM aportes.reembolso r
              JOIN aportes.pago p ON p.id = r.pago_id
             WHERE COALESCE((SELECT h.estado_nuevo FROM aportes.historial_estado_reembolso h
                              WHERE h.reembolso_id = r.id ORDER BY h.fecha_hora DESC, h.id DESC LIMIT 1),
                            r.estado) = 'SOLICITADO'
               AND (?::timestamptz IS NULL OR (r.fecha_solicitud, r.id) > (?::timestamptz, ?::uuid))
             ORDER BY r.fecha_solicitud, r.id
             LIMIT ?""";

    public List<Pendiente> pagina(DSLContext dsl, OffsetDateTime despuesDe, UUID despuesDeId, int limite) {
        return dsl.fetch(PAGINA, despuesDe, despuesDe, despuesDeId, limite).map(r -> {
            var moneda = Moneda.valueOf(r.get("moneda", String.class).trim());
            return new Pendiente(
                    r.get("id", UUID.class),
                    r.get("pago_id", UUID.class),
                    r.get("motivo", String.class),
                    Dinero.de(r.get("monto", BigDecimal.class), moneda),
                    Dinero.de(r.get("monto_del_pago", BigDecimal.class), moneda),
                    r.get("solicitado_por", UUID.class),
                    r.get("fecha_solicitud", OffsetDateTime.class));
        });
    }

    public record Pendiente(
            UUID reembolsoId,
            UUID pagoId,
            String motivo,
            Dinero monto,
            Dinero montoDelPago,
            UUID solicitadoPor,
            OffsetDateTime solicitadoEn) {}
}
