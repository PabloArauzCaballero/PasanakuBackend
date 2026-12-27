package bo.aportaya.aportes.infraestructura;

import java.util.UUID;
import org.jooq.DSLContext;

/** Por donde entro un pago. */
public final class CanalDelPagoRepositorio {

    private CanalDelPagoRepositorio() {}

    public static String de(DSLContext dsl, UUID pagoId) {
        return dsl.fetchSingle("SELECT canal FROM aportes.pago WHERE id = ?", pagoId)
                .get(0, String.class);
    }
}
