package bo.aportaya.aportes.infraestructura;

import bo.aportaya.plataforma.datos.Datos;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/** R-BIL-59 · las claves cerradas de los pagos de una cuota. */
@Component
public class ClaveDePagoRepositorio {

    /** Con la cuota bloqueada. */
    public boolean estaCerrada(DSLContext dsl, UUID obligacionId, String clave) {
        return dsl.fetchOptional(
                        "SELECT 1 FROM aportes.clave_de_pago_cerrada WHERE obligacion_id = ? AND clave_idempotencia = ?",
                        obligacionId,
                        clave)
                .isPresent();
    }

    /** El mismo bloqueo que toma el pago, sin esperar: falso si alguien la tiene, o si esta sesion no la ve. */
    public boolean bloquearCuota(DSLContext dsl, UUID obligacionId) {
        return dsl.fetchOptional(
                        "SELECT id FROM aportes.obligacion_aporte WHERE id = ? FOR UPDATE SKIP LOCKED", obligacionId)
                .isPresent();
    }

    /** Repetir el cierre no cambia nada. La base rechaza cerrar la de un pago que ya existe. */
    public void cerrar(DSLContext sesion, UUID obligacionId, String clave, UUID quien) {
        Datos.comoSistema(
                sesion,
                () -> sesion.execute(
                        """
                        INSERT INTO aportes.clave_de_pago_cerrada (obligacion_id, clave_idempotencia, cerrada_por, cerrada_en)
                        VALUES (?, ?, ?, clock_timestamp())
                        ON CONFLICT (obligacion_id, clave_idempotencia) DO NOTHING
                        """,
                        obligacionId,
                        clave,
                        quien));
    }
}
