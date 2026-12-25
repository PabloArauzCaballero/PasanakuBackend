package bo.aportaya.tarifas.infraestructura;

import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/** CU-33 · las devoluciones de comision que esperan a otra persona, de la mas vieja a la mas nueva. Solo lee. */
@Component
public class DevolucionesPendientesRepositorio {

    /** SQL-SEGURO: literal de texto, sin entrada interpolada. */
    private static final String PAGINA =
            """
            SELECT d.id, d.devengo_id, d.motivo, d.detalle, d.forma, d.monto_devuelto, d.solicitada_por, d.solicitada_en,
                   v.moneda, v.usuario_obligado_id
              FROM tarifas.devolucion_comision d
              JOIN tarifas.devengo_comision v ON v.id = d.devengo_id
             WHERE d.estado = 'SOLICITADA'
               AND (?::timestamptz IS NULL OR (d.solicitada_en, d.id) > (?::timestamptz, ?::uuid))
             ORDER BY d.solicitada_en, d.id
             LIMIT ?""";

    public List<Pendiente> pagina(DSLContext dsl, OffsetDateTime despuesDe, UUID despuesDeId, int limite) {
        return dsl.fetch(PAGINA, despuesDe, despuesDe, despuesDeId, limite)
                .map(r -> new Pendiente(
                        r.get("id", UUID.class),
                        r.get("devengo_id", UUID.class),
                        r.get("motivo", String.class),
                        r.get("detalle", String.class),
                        r.get("forma", String.class),
                        Dinero.de(
                                r.get("monto_devuelto", BigDecimal.class),
                                Moneda.valueOf(r.get("moneda", String.class).trim())),
                        r.get("solicitada_por", UUID.class),
                        r.get("solicitada_en", OffsetDateTime.class),
                        r.get("usuario_obligado_id", UUID.class)));
    }

    /** {@code solicitadaPor} nulo: es anterior a los cuatro ojos y no se autoriza (AP-CU33-04). */
    public record Pendiente(
            UUID devolucionId,
            UUID devengoId,
            String motivo,
            String detalle,
            String forma,
            Dinero monto,
            UUID solicitadaPor,
            OffsetDateTime solicitadaEn,
            UUID quienPago) {}
}
