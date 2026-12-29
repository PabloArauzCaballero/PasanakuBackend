package bo.aportaya.aportes.infraestructura;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Repository;

/** CU-19 · los reembolsos aprobados cuya plata el libro todavia no confirmo (los que cuenta ALR-75). */
@Repository
public class ReembolsosPorDevolverRepositorio {

    /** SQL-SEGURO: literal de texto, sin entrada interpolada. */
    private static final String PAGINA =
            """
            SELECT r.id, r.pago_id, p.canal, r.monto, p.moneda, r.motivo, h.fecha_hora
              FROM aportes.historial_estado_reembolso h
              JOIN aportes.reembolso r ON r.id = h.reembolso_id
              JOIN aportes.pago p ON p.id = r.pago_id
             WHERE h.estado_nuevo = 'APROBADO'
               AND NOT EXISTS (SELECT 1 FROM aportes.historial_estado_reembolso s
                                WHERE s.reembolso_id = h.reembolso_id AND s.estado_anterior = 'APROBADO')
               AND (?::timestamptz IS NULL OR (h.fecha_hora, r.id) > (?::timestamptz, ?::uuid))
             ORDER BY h.fecha_hora, r.id
             LIMIT ?""";

    public List<PorDevolver> pagina(DSLContext dsl, OffsetDateTime despuesDe, UUID despuesDeId, int limite) {
        return dsl.fetch(PAGINA, despuesDe, despuesDe, despuesDeId, limite)
                .map(f -> new PorDevolver(
                        f.get("id", UUID.class),
                        f.get("pago_id", UUID.class),
                        f.get("canal", String.class),
                        f.get("monto", BigDecimal.class),
                        f.get("moneda", String.class).trim(),
                        f.get("motivo", String.class),
                        f.get("fecha_hora", OffsetDateTime.class)));
    }

    public record PorDevolver(
            UUID reembolsoId,
            UUID pagoId,
            String canal,
            BigDecimal monto,
            String moneda,
            String motivo,
            OffsetDateTime aprobadoEn) {}
}
