package bo.aportaya.nucleofinanciero.infraestructura;

import bo.aportaya.nucleofinanciero.dominio.SolicitudDeReverso;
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

/** CU-14 · todos los reversos pedidos y en que quedaron. Solo lee. */
@Component
public class SolicitudesDeReversoRepositorio {

    /**
     * Lo pedido y, aparte, los reversos de antes de que existiera la solicitud: su tabla solo guardo quien autorizo. Un reverso
     * ejecutado sin transaccion espejo es el que no tuvo saldo: dejo una deuda.
     */
    private static final String PAGINA =
            """
            WITH pedidos AS (
              SELECT s.id, s.transaccion_original_id, s.tipo, s.motivo, s.estado, s.solicitada_por, s.solicitada_en,
                     COALESCE(s.autorizada_por, s.rechazada_por) AS resuelta_por, s.resuelta_en, s.motivo_rechazo,
                     r.transaccion_reverso_id,
                     s.estado = 'EJECUTADA' AND nucleo_financiero.fn_bil_restitucion_pendiente(r.id) > 0 AS restitucion
                FROM nucleo_financiero.solicitud_reverso s
                LEFT JOIN nucleo_financiero.reverso_transaccion r ON r.id = s.reverso_transaccion_id
              UNION ALL
              SELECT r.id, r.transaccion_original_id, r.tipo, r.motivo,
                     CASE r.estado WHEN 'EJECUTADO' THEN 'EJECUTADA' WHEN 'RECHAZADO' THEN 'RECHAZADA' ELSE 'SOLICITADA' END,
                     NULL::uuid, r.solicitada_en, r.autorizada_por, r.ejecutada_en, NULL::varchar,
                     r.transaccion_reverso_id,
                     r.estado = 'EJECUTADO' AND r.transaccion_reverso_id IS NULL
                FROM nucleo_financiero.reverso_transaccion r
               WHERE NOT EXISTS (SELECT 1 FROM nucleo_financiero.solicitud_reverso s WHERE s.reverso_transaccion_id = r.id))
            SELECT p.*, t.tipo AS tipo_de_transaccion, t.monto_total, t.moneda,
                   CASE WHEN t.origen_tipo = 'OBLIGACION_APORTE' AND t.tipo <> 'DEVOLUCION' THEN t.origen_id END AS obligacion_id
              FROM pedidos p
              JOIN nucleo_financiero.transaccion_billetera t ON t.id = p.transaccion_original_id
             WHERE (?::varchar IS NULL OR p.estado = ?::varchar)
               AND (?::timestamptz IS NULL OR (p.solicitada_en, p.id) < (?::timestamptz, ?::uuid))
             ORDER BY p.solicitada_en DESC, p.id DESC
             LIMIT ?""";

    public List<SolicitudDeReverso> pagina(
            DSLContext dsl,
            Optional<String> estado,
            Optional<OffsetDateTime> antesDe,
            Optional<UUID> antesDeId,
            int limite) {
        var cual = estado.orElse(null);
        var desde = antesDe.orElse(null);
        return dsl.fetch(PAGINA, cual, cual, desde, desde, antesDeId.orElse(null), limite)
                .map(SolicitudesDeReversoRepositorio::solicitud);
    }

    public boolean hayPendiente(DSLContext dsl, UUID transaccionId) {
        return Boolean.TRUE.equals(dsl.fetchValue(
                """
                SELECT EXISTS (SELECT 1 FROM nucleo_financiero.solicitud_reverso
                                WHERE transaccion_original_id = ? AND estado = 'SOLICITADA')""",
                transaccionId));
    }

    private static SolicitudDeReverso solicitud(Record r) {
        return new SolicitudDeReverso(
                r.get("id", UUID.class),
                r.get("transaccion_original_id", UUID.class),
                r.get("tipo_de_transaccion", String.class),
                Optional.ofNullable(r.get("obligacion_id", UUID.class)),
                r.get("tipo", String.class),
                r.get("motivo", String.class),
                Dinero.de(
                        r.get("monto_total", BigDecimal.class),
                        Moneda.valueOf(r.get("moneda", String.class).trim())),
                r.get("estado", String.class),
                Optional.ofNullable(r.get("solicitada_por", UUID.class)),
                r.get("solicitada_en", OffsetDateTime.class),
                Optional.ofNullable(r.get("resuelta_por", UUID.class)),
                Optional.ofNullable(r.get("resuelta_en", OffsetDateTime.class)),
                Optional.ofNullable(r.get("motivo_rechazo", String.class)),
                Optional.ofNullable(r.get("transaccion_reverso_id", UUID.class)),
                r.get("restitucion", Boolean.class));
    }
}
