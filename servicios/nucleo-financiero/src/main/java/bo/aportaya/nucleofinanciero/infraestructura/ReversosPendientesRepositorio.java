package bo.aportaya.nucleofinanciero.infraestructura;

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

/** CU-14 · las solicitudes de reverso que esperan a otra persona, y el asiento que escribirian. Solo lee. */
@Component
public class ReversosPendientesRepositorio {

    /**
     * De la mas vieja a la mas nueva. {@code tiene_parte} mira solo las billeteras personales: los miembros de un negocio o un
     * grupo viven en otro servicio y se comprueban al decidir.
     */
    private static final String PAGINA =
            """
            SELECT s.id, s.transaccion_original_id, s.tipo, s.motivo, s.solicitada_por, s.solicitada_en,
                   t.tipo AS tipo_de_transaccion, t.monto_total, t.moneda, t.ocurrida_en, t.asiento_contable_id,
                   EXISTS (
                     SELECT 1 FROM nucleo_financiero.movimiento_billetera m
                       JOIN nucleo_financiero.cuenta_billetera c ON c.id = m.cuenta_billetera_id
                      WHERE m.transaccion_id = t.id AND c.usuario_id = ?) AS tiene_parte
              FROM nucleo_financiero.solicitud_reverso s
              JOIN nucleo_financiero.transaccion_billetera t ON t.id = s.transaccion_original_id
             WHERE s.estado = 'SOLICITADA'
               AND (?::timestamptz IS NULL OR (s.solicitada_en, s.id) > (?::timestamptz, ?::uuid))
             ORDER BY s.solicitada_en, s.id
             LIMIT ?""";

    public List<Pendiente> pagina(
            DSLContext dsl,
            UUID quienMira,
            Optional<OffsetDateTime> despuesDe,
            Optional<UUID> despuesDeId,
            int limite) {
        var desde = despuesDe.orElse(null);
        return dsl.fetch(PAGINA, quienMira, desde, desde, despuesDeId.orElse(null), limite)
                .map(ReversosPendientesRepositorio::pendiente);
    }

    /** Las lineas del asiento original con debe y haber cruzados: es lo que escribe {@code ContraAsientoDelReverso}. */
    public List<Linea> contraAsiento(DSLContext dsl, UUID asientoId) {
        return dsl.fetch(
                        """
                        SELECT c.codigo, c.nombre, m.haber AS debe, m.debe AS haber, m.moneda
                          FROM nucleo_financiero.movimiento_contable m
                          JOIN nucleo_financiero.cuenta_contable c ON c.id = m.cuenta_id
                         WHERE m.asiento_id = ?
                         ORDER BY (m.haber > 0) DESC, c.codigo, m.id""",
                        asientoId)
                .map(r -> new Linea(
                        r.get("codigo", String.class),
                        r.get("nombre", String.class),
                        dinero(r, "debe"),
                        dinero(r, "haber")));
    }

    private static Dinero dinero(Record r, String columna) {
        return Dinero.de(
                r.get(columna, BigDecimal.class),
                Moneda.valueOf(r.get("moneda", String.class).trim()));
    }

    private static Pendiente pendiente(Record r) {
        return new Pendiente(
                r.get("id", UUID.class),
                r.get("transaccion_original_id", UUID.class),
                r.get("tipo_de_transaccion", String.class),
                r.get("ocurrida_en", OffsetDateTime.class),
                r.get("tipo", String.class),
                r.get("motivo", String.class),
                r.get("solicitada_por", UUID.class),
                r.get("solicitada_en", OffsetDateTime.class),
                dinero(r, "monto_total"),
                Optional.ofNullable(r.get("asiento_contable_id", UUID.class)),
                r.get("tiene_parte", Boolean.class));
    }

    public record Linea(String cuentaCodigo, String cuentaNombre, Dinero debe, Dinero haber) {}

    public record Pendiente(
            UUID solicitudId,
            UUID transaccionOriginalId,
            String tipoDeTransaccion,
            OffsetDateTime ocurridaEn,
            String tipo,
            String motivo,
            UUID solicitadaPor,
            OffsetDateTime solicitadaEn,
            Dinero monto,
            Optional<UUID> asientoId,
            boolean tieneParte) {}
}
