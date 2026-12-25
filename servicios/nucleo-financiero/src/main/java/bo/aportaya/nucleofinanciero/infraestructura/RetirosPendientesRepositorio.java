package bo.aportaya.nucleofinanciero.infraestructura;

import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/** Los retiros sin terminar, de personas y de negocios, para Tesoreria. Sin nombres, cuentas ni destino. */
@Component
public class RetirosPendientesRepositorio {

    /** Del que mas espera al mas nuevo, con desempate por id. */
    public List<RetiroPendiente> listar(DSLContext dsl, Optional<Cursor> despuesDe, int limite) {
        var desde = despuesDe.map(Cursor::solicitadoEn).orElse(null);
        return dsl.fetch(
                        """
                        SELECT o.id, c.tipo = 'SOCIO_COMERCIAL' AS de_negocio, o.estado, o.monto_neto, o.moneda,
                               o.solicitada_en, o.ventana_enfriamiento_hasta
                          FROM nucleo_financiero.orden_retiro o
                          JOIN nucleo_financiero.cuenta_billetera c ON c.id = o.cuenta_billetera_id
                         WHERE o.estado IN ('AUTORIZADA', 'EN_PROCESO')
                           AND (?::timestamptz IS NULL OR (o.solicitada_en, o.id) > (?::timestamptz, ?::uuid))
                         ORDER BY o.solicitada_en, o.id
                         LIMIT ?
                        """,
                        desde,
                        desde,
                        despuesDe.map(Cursor::ordenId).orElse(null),
                        limite)
                .map(f -> new RetiroPendiente(
                        f.get("id", UUID.class),
                        f.get("de_negocio", Boolean.class),
                        f.get("estado", String.class),
                        Dinero.de(
                                f.get("monto_neto", BigDecimal.class),
                                Moneda.valueOf(f.get("moneda", String.class).strip())),
                        f.get("solicitada_en", OffsetDateTime.class),
                        Optional.ofNullable(f.get("ventana_enfriamiento_hasta", OffsetDateTime.class))));
    }

    public record Cursor(OffsetDateTime solicitadoEn, UUID ordenId) {}

    public record RetiroPendiente(
            UUID ordenId,
            boolean deNegocio,
            String estado,
            Dinero neto,
            OffsetDateTime solicitadoEn,
            Optional<OffsetDateTime> noAntesDe) {}
}
