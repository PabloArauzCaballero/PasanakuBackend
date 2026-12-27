package bo.aportaya.nucleofinanciero.infraestructura;

import bo.aportaya.plataforma.dominio.Dinero;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;

/** CU-11 (condicion 181) · si esta billetera ya pidio un retiro igual: mismo importe y mismo destino. */
public final class RetiroIgualRepositorio {

    /** El ultimo igual que sigue en camino, o que se pidio despues de {@code desde}. Uno rechazado no cuenta: la plata volvio. */
    public Optional<Igual> buscar(DSLContext dsl, UUID cuenta, UUID destino, Dinero monto, OffsetDateTime desde) {
        return dsl.fetchOptional(
                        """
                        SELECT id, estado, solicitada_en FROM nucleo_financiero.orden_retiro
                         WHERE cuenta_billetera_id = ? AND instrumento_destino_id = ?
                           AND monto_solicitado = ? AND moneda = ?
                           AND (estado IN ('PENDIENTE', 'AUTORIZADA', 'EN_PROCESO') OR (estado = 'PAGADA' AND solicitada_en >= CAST(? AS timestamptz)))
                         ORDER BY solicitada_en DESC, id LIMIT 1
                        """,
                        cuenta,
                        destino,
                        monto.monto(),
                        monto.moneda().name(),
                        desde)
                .map(f -> new Igual(
                        f.get("id", UUID.class),
                        f.get("estado", String.class),
                        f.get("solicitada_en", OffsetDateTime.class)));
    }

    public record Igual(UUID ordenId, String estado, OffsetDateTime pedidoEn) {}
}
