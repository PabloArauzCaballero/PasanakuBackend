package bo.aportaya.nucleofinanciero.infraestructura;

import java.util.List;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * Las entregas asentadas en el mayor cuya plata nunca salio de la billetera del grupo. Solo lectura. El movimiento se busca
 * por los tres enlaces posibles: tomar por faltante uno que ya existe la sacaria dos veces.
 */
@Component
public class EntregasSinBilleteraRepositorio {

    public List<UUID> asientos(DSLContext dsl, int limite) {
        return dsl.fetch(
                        """
                        SELECT a.id FROM nucleo_financiero.asiento_contable a
                         WHERE a.origen_tipo = 'ENTREGA' AND a.estado = 'CONFIRMADO' AND a.grupo_id IS NOT NULL
                           AND NOT EXISTS (SELECT 1 FROM nucleo_financiero.asiento_contable r
                                            WHERE r.asiento_reversa_id = a.id)
                           AND NOT EXISTS (SELECT 1 FROM nucleo_financiero.transaccion_billetera t
                                            WHERE t.tipo = 'ENTREGA_DE_FONDO'
                                              AND (t.origen_id = a.origen_id OR t.id = a.origen_id OR t.asiento_contable_id = a.id))
                         ORDER BY a.numero LIMIT ?
                        """,
                        limite)
                .getValues("id", UUID.class);
    }
}
