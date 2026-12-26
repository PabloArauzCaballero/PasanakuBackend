package bo.aportaya.nucleofinanciero.infraestructura;

import bo.aportaya.plataforma.dominio.Dinero;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;

/** CU-12 (condicion 286) · si esta persona ya mando lo mismo, a la misma billetera y desde la misma, hace poco. */
public final class TransferenciaIgualRepositorio {

    /**
     * La ultima desde {@code desde}. Tambien cuenta la que se pago con el QR de esa persona: la plata salio dos veces igual. Una
     * reversada no: la plata volvio.
     */
    public Optional<Igual> buscar(
            DSLContext dsl, UUID titular, UUID origen, UUID destino, Dinero monto, OffsetDateTime desde) {
        return dsl.fetchOptional(
                        """
                        SELECT t.transaccion_id, t.ejecutada_en
                          FROM nucleo_financiero.transferencia_p2p t
                          JOIN nucleo_financiero.cuenta_billetera c ON c.id = t.cuenta_billetera_origen_id
                         WHERE t.cuenta_billetera_origen_id = ? AND c.usuario_id = ?
                           AND t.cuenta_billetera_destino_id = ? AND t.monto = ? AND t.moneda = ?
                           AND t.estado = 'EJECUTADA' AND t.ejecutada_en >= CAST(? AS timestamptz)
                           AND NOT EXISTS (SELECT 1 FROM nucleo_financiero.reverso_transaccion r
                                            WHERE r.transaccion_original_id = t.transaccion_id AND r.estado = 'EJECUTADO')
                         ORDER BY t.ejecutada_en DESC, t.id LIMIT 1
                        """,
                        origen,
                        titular,
                        destino,
                        monto.monto(),
                        monto.moneda().name(),
                        desde)
                .map(f -> new Igual(f.get("transaccion_id", UUID.class), f.get("ejecutada_en", OffsetDateTime.class)));
    }

    public record Igual(UUID transaccionId, OffsetDateTime ejecutadaEn) {}
}
