package bo.aportaya.garantia.infraestructura;

import bo.aportaya.plataforma.dominio.Dinero;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.jooq.DSLContext;

/** R-GAR-20 · lo que el fondo tenia que descontar y no pudo. Append-only: se resuelve con un movimiento, no editandolo. */
public class DevolucionSinSaldoRepositorio {

    /** ¿Esa devolucion ya se desconto, o ya quedo pendiente? En los dos casos un aviso repetido no hace nada. */
    public boolean yaTratada(DSLContext dsl, UUID fondoId, String clave, String camino, UUID transaccionId) {
        return Boolean.TRUE.equals(dsl.fetchSingle(
                        """
                        SELECT EXISTS (SELECT 1 FROM garantia.movimiento_fondo
                                        WHERE fondo_id = ? AND clave_idempotencia = ?)
                            OR EXISTS (SELECT 1 FROM garantia.devolucion_sin_saldo
                                        WHERE camino = ? AND transaccion_devolucion_id = ?)
                        """,
                        fondoId,
                        clave,
                        camino,
                        transaccionId)
                .get(0, Boolean.class));
    }

    public void registrar(
            DSLContext dsl,
            UUID fondoId,
            String camino,
            UUID transaccionId,
            Dinero monto,
            Dinero saldoDelFondo,
            UUID correlationId,
            OffsetDateTime ahora) {
        dsl.execute(
                """
                INSERT INTO garantia.devolucion_sin_saldo
                       (fondo_id, camino, transaccion_devolucion_id, monto, moneda, saldo_del_fondo, correlation_id, detectado_en)
                VALUES (?::uuid, ?, ?::uuid, ?, ?, ?, ?::uuid, ?::timestamptz)
                """,
                fondoId,
                camino,
                transaccionId,
                monto.monto(),
                monto.moneda().name(),
                saldoDelFondo.monto(),
                correlationId,
                ahora);
    }
}
