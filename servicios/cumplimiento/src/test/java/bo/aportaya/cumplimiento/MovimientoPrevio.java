package bo.aportaya.cumplimiento;

import java.time.OffsetDateTime;
import java.util.UUID;
import org.jooq.DSLContext;

/** El movimiento del que sale otro: el capital de un rescate (R-BIL-39) o lo que se devuelve (R-BIL-51). Sin persona. */
final class MovimientoPrevio {

    private MovimientoPrevio() {}

    static void devuelto(DSLContext t, UUID previa, UUID id, String tipo, String monto, String moneda) {
        t.execute(
                """
                INSERT INTO nucleo_financiero.devolucion_de_movimiento
                    (transaccion_original_id, via, monto, moneda, transaccion_id)
                VALUES (?, ?, ?::numeric, ?, ?)
                """,
                previa,
                "REVERSO".equals(tipo) ? "REVERSO" : "REEMBOLSO",
                monto,
                moneda,
                id);
    }

    static UUID sembrar(DSLContext t, UUID puente, String monto, String moneda, OffsetDateTime cuando, UUID orden) {
        UUID id = UUID.randomUUID();
        t.execute(
                """
                INSERT INTO nucleo_financiero.transaccion_billetera
                    (id, tipo, estado, moneda, monto_total, origen_tipo, origen_id,
                     clave_idempotencia, canal, ocurrida_en, registrada_en)
                VALUES (?, 'INVERSION', 'APLICADA', ?, ?::numeric, 'ORDEN_RECARGA', ?, ?, 'APP', ?::timestamptz,
                        ?::timestamptz)
                """,
                id,
                moneda,
                monto,
                orden,
                "uif-" + id,
                cuando.toString(),
                cuando.toString());
        movimiento(t, id, puente, "DEBITO", monto, 1);
        movimiento(t, id, puente, "CREDITO", monto, 2);
        return id;
    }

    static void movimiento(DSLContext t, UUID transaccionId, UUID cuentaId, String sentido, String monto, int orden) {
        t.execute(
                """
                INSERT INTO nucleo_financiero.movimiento_billetera
                    (id, transaccion_id, cuenta_billetera_id, orden, sentido, monto,
                     saldo_disponible_posterior, saldo_retenido_posterior, glosa, registrado_en)
                VALUES (gen_random_uuid(), ?, ?, ?, ?, ?::numeric, 0, 0, 'Prueba de carril', now())
                """,
                transaccionId,
                cuentaId,
                (short) orden,
                sentido,
                monto);
    }
}
