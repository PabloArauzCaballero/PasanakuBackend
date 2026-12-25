package bo.aportaya.nucleofinanciero.infraestructura;

import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/** Condicion 132 · de que pago nacio una transaccion, para saber si alguien puede reversarla a mano. Solo lee. */
@Component
public class PagosSinReversaDirectaRepositorio {

    /** El pago a un aliado nace de la retencion de la compra y se hace recien con la entrega confirmada (CU-13). */
    public boolean esCompraEntregada(DSLContext dsl, UUID transaccionId) {
        return existe(
                dsl,
                """
                SELECT EXISTS (
                  SELECT 1 FROM nucleo_financiero.transaccion_billetera t
                    JOIN nucleo_financiero.retencion_saldo r ON r.id = t.origen_id
                   WHERE t.id = ? AND t.origen_tipo = 'COMPRA_A_ALIADO')""",
                transaccionId);
    }

    /**
     * El QR dinamico guarda su transaccion y el pago a un negocio se reconoce por su origen sin retencion. El QR estatico entre
     * personas no guarda nada: queda como una transferencia, y solo el evento que publico dice que fue con QR.
     */
    public boolean esPagoConQr(DSLContext dsl, UUID transaccionId) {
        return existe(
                        dsl,
                        """
                        SELECT EXISTS (SELECT 1 FROM nucleo_financiero.qr_transferencia WHERE transaccion_id = ?)""",
                        transaccionId)
                || existe(
                        dsl,
                        """
                        SELECT EXISTS (
                          SELECT 1 FROM nucleo_financiero.transaccion_billetera t
                           WHERE t.id = ? AND t.origen_tipo = 'COMPRA_A_ALIADO'
                             AND NOT EXISTS (SELECT 1 FROM nucleo_financiero.retencion_saldo r WHERE r.id = t.origen_id))""",
                        transaccionId)
                || existe(
                        dsl,
                        """
                        SELECT EXISTS (
                          SELECT 1 FROM nucleo_financiero.evento_dominio
                           WHERE tipo = 'nucleo_financiero.qr_pagado' AND payload->>'transaccionId' = ?::text)""",
                        transaccionId);
    }

    /**
     * Una cuota pagada con QR entro del banco: la debita la cuenta puente de custodia, que no es de nadie, y no la billetera de una
     * persona. Se mira el libro, que no se depura. Una pata que no se puede ver cuenta como del puente: ante la duda, no se reversa.
     */
    public boolean esCuotaConQr(DSLContext dsl, UUID transaccionId) {
        return existe(
                dsl,
                """
                SELECT EXISTS (
                  SELECT 1 FROM nucleo_financiero.transaccion_billetera t
                    JOIN nucleo_financiero.movimiento_billetera m ON m.transaccion_id = t.id AND m.sentido = 'DEBITO'
                    LEFT JOIN nucleo_financiero.cuenta_billetera c ON c.id = m.cuenta_billetera_id
                   WHERE t.id = ? AND t.origen_tipo = 'OBLIGACION_APORTE'
                     AND c.usuario_id IS NULL AND c.grupo_id IS NULL AND c.socio_comercial_id IS NULL)""",
                transaccionId);
    }

    private static boolean existe(DSLContext dsl, String sql, UUID transaccionId) {
        return Boolean.TRUE.equals(dsl.fetchValue(sql, transaccionId));
    }
}
