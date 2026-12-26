package bo.aportaya.garantia.infraestructura;

import bo.aportaya.plataforma.datos.Datos;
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

    /**
     * Cuantas siguen sin resolver: esta resuelta la que ya tiene su movimiento, con el mismo camino y la misma transaccion. Se
     * lee como sistema: a quien no es privilegiado RLS se las esconde, y un cero falso dejaria repartir el fondo.
     */
    public int abiertas(DSLContext dsl, UUID fondoId) {
        return Datos.comoSistema(dsl, () -> dsl.fetchSingle(
                        """
                        SELECT count(*)::int FROM garantia.devolucion_sin_saldo d
                         WHERE d.fondo_id = ?
                           AND NOT EXISTS (SELECT 1 FROM garantia.movimiento_fondo m
                                            WHERE m.fondo_id = d.fondo_id AND m.tipo = 'AJUSTE_CONTABLE'
                                              AND m.referencia_tipo = d.camino
                                              AND m.referencia_id = d.transaccion_devolucion_id)
                        """,
                        fondoId)
                .get(0, Integer.class));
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
