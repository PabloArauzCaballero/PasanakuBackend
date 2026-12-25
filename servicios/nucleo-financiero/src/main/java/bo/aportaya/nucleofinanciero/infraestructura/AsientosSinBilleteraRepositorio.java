package bo.aportaya.nucleofinanciero.infraestructura;

import bo.aportaya.nucleofinanciero.dominio.HechoConBilletera;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/**
 * Las entregas y coberturas asentadas cuya plata nunca se movio en la billetera. Solo lectura. El movimiento se busca por los
 * tres enlaces posibles: tomar por faltante uno que ya existe la moveria dos veces. Un contra-asiento no es un faltante, y la
 * salida de un pago que el banco devolvio no cuenta como la del pago nuevo.
 */
@Component
public class AsientosSinBilleteraRepositorio {

    public record Pendiente(UUID asientoId, long numero) {}

    /** La transaccion de billetera de ESE asiento. A lo sumo una (R-BIL-33). */
    public Optional<UUID> movimientoDe(DSLContext dsl, HechoConBilletera hecho, UUID asientoId) {
        return dsl.select(DSL.field("id", UUID.class))
                .from(DSL.table(DSL.name("nucleo_financiero", "transaccion_billetera")))
                .where(DSL.field("asiento_contable_id", UUID.class).eq(asientoId))
                .and(DSL.field("tipo", String.class).eq(hecho.tipoDeTransaccion()))
                .fetchOptional(r -> r.value1());
    }

    public List<Pendiente> de(DSLContext dsl, HechoConBilletera hecho, long despuesDelNumero, int limite) {
        return dsl.fetch(
                        """
                        SELECT a.id, a.numero FROM nucleo_financiero.asiento_contable a
                         WHERE a.origen_tipo = ? AND a.estado = 'CONFIRMADO' AND a.asiento_reversa_id IS NULL AND a.grupo_id IS NOT NULL AND a.numero > ?
                           AND NOT EXISTS (SELECT 1 FROM nucleo_financiero.asiento_contable r
                                            WHERE r.asiento_reversa_id = a.id)
                           AND NOT EXISTS (SELECT 1 FROM nucleo_financiero.transaccion_billetera t
                                            WHERE t.tipo = ?
                                              AND (t.origen_id = a.origen_id OR t.id = a.origen_id OR t.asiento_contable_id = a.id)
                                              AND NOT EXISTS (SELECT 1 FROM nucleo_financiero.asiento_contable d
                                                               WHERE d.asiento_reversa_id = t.asiento_contable_id))
                         ORDER BY a.numero LIMIT ?
                        """,
                        hecho.origenDelAsiento(),
                        despuesDelNumero,
                        hecho.tipoDeTransaccion(),
                        limite)
                .map(f -> new Pendiente(f.get("id", UUID.class), f.get("numero", Long.class)));
    }
}
