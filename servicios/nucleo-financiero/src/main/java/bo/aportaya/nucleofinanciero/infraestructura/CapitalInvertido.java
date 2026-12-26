package bo.aportaya.nucleofinanciero.infraestructura;

import bo.aportaya.plataforma.datos.Datos;
import java.util.UUID;
import org.jooq.DSLContext;

/** R-BIL-39 · el capital de una inversion se devuelve una sola vez, por el rescate o por el reverso. */
public final class CapitalInvertido {

    private CapitalInvertido() {}

    /**
     * ¿Reversar esto pagaria dos veces el mismo capital? Pasa al reversar una inversion ya rescatada: el rescate devolvio la
     * plata y el reverso la devolveria otra vez, desde el capital de otra persona (R-BIL-39). La base lo garantiza; se pregunta
     * antes, con las cuentas ya bloqueadas, para devolver el codigo del contrato. Lectura de sistema: la custodia no es de nadie.
     */
    public static boolean sePagariaDosVeces(DSLContext dsl, UUID transaccionOriginalId) {
        return Datos.comoSistema(dsl, () -> dsl.fetchOptional(
                        """
                        SELECT nucleo_financiero.fn_bil_capital_en_custodia(o.orden, t.moneda::text)
                               + (SELECT COALESCE(SUM(CASE WHEN m.sentido = 'CREDITO' THEN -m.monto ELSE m.monto END), 0)
                                    FROM nucleo_financiero.movimiento_billetera m
                                    JOIN nucleo_financiero.cuenta_billetera c ON c.id = m.cuenta_billetera_id
                                   WHERE m.transaccion_id = t.id AND c.tipo = 'CUSTODIA_INVERSION') < 0 AS pasaria
                          FROM nucleo_financiero.transaccion_billetera t
                          CROSS JOIN LATERAL (SELECT nucleo_financiero.fn_bil_orden_de_inversion(t.id) AS orden) o
                         WHERE t.id = ? AND o.orden IS NOT NULL
                        """,
                        transaccionOriginalId)
                .map(f -> f.get("pasaria", Boolean.class))
                .orElse(false));
    }
}
