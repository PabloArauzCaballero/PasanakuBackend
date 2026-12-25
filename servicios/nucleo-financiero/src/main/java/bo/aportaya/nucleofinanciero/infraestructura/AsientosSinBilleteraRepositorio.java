package bo.aportaya.nucleofinanciero.infraestructura;

import bo.aportaya.nucleofinanciero.dominio.HechoConBilletera;
import java.util.List;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * Las entregas y coberturas asentadas cuya plata nunca se movio en la billetera. Solo lectura. El movimiento se busca por los
 * tres enlaces posibles: tomar por faltante uno que ya existe la moveria dos veces.
 */
@Component
public class AsientosSinBilleteraRepositorio {

    public record Pendiente(UUID asientoId, long numero) {}

    public List<Pendiente> de(DSLContext dsl, HechoConBilletera hecho, long despuesDelNumero, int limite) {
        return dsl.fetch(
                        """
                        SELECT a.id, a.numero FROM nucleo_financiero.asiento_contable a
                         WHERE a.origen_tipo = ? AND a.estado = 'CONFIRMADO' AND a.grupo_id IS NOT NULL AND a.numero > ?
                           AND NOT EXISTS (SELECT 1 FROM nucleo_financiero.asiento_contable r
                                            WHERE r.asiento_reversa_id = a.id)
                           AND NOT EXISTS (SELECT 1 FROM nucleo_financiero.transaccion_billetera t
                                            WHERE t.tipo = ?
                                              AND (t.origen_id = a.origen_id OR t.id = a.origen_id OR t.asiento_contable_id = a.id))
                         ORDER BY a.numero LIMIT ?
                        """,
                        hecho.origenDelAsiento(),
                        despuesDelNumero,
                        hecho.tipoDeTransaccion(),
                        limite)
                .map(f -> new Pendiente(f.get("id", UUID.class), f.get("numero", Long.class)));
    }
}
