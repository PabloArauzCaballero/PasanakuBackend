package bo.aportaya.tarifas.infraestructura;

import java.time.OffsetDateTime;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/** CU-33 · la otra salida de una devolucion pedida (R-TAR-25), con quien, cuando y por que. */
@Component
public class RechazoDeDevolucionRepositorio {

    /** La precondicion va en la escritura (regla 96.3.2). */
    public boolean rechazar(DSLContext dsl, UUID devolucionId, UUID quien, String motivo, OffsetDateTime ahora) {
        return dsl.execute(
                        """
                        UPDATE tarifas.devolucion_comision
                           SET estado = 'RECHAZADA', rechazada_por = ?, motivo_rechazo = ?, rechazada_en = ?::timestamptz
                         WHERE id = ? AND estado = 'SOLICITADA'""",
                        quien,
                        motivo,
                        ahora,
                        devolucionId)
                == 1;
    }

    /** Si ya la rechazo esa misma persona: es el mismo pedido otra vez. */
    public boolean laRechazo(DSLContext dsl, UUID devolucionId, UUID quien) {
        return Boolean.TRUE.equals(dsl.fetchValue(
                "SELECT EXISTS (SELECT 1 FROM tarifas.devolucion_comision WHERE id = ? AND rechazada_por = ?)",
                devolucionId,
                quien));
    }
}
