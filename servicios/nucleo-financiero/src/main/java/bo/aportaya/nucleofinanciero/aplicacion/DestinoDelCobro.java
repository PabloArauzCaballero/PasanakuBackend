package bo.aportaya.nucleofinanciero.aplicacion;

import java.util.Optional;

/**
 * Adonde va un aporte cobrado: SIEMPRE al pozo del grupo. Solo cambia el rotulo del movimiento.
 *
 * <p>H2.S1.M9 · el recargo por mora ya no entra a una billetera de sistema del fondo de garantia (la «cobertura del
 * fondo» vieja): el recargo del modelo A lo calcula y lo aplica {@code garantia} a favor del perjudicado, que es el pozo
 * del grupo (supuesto S3, a confirmar con Pablo y Cumplimiento). Un cobro de una obligacion {@code RECARGO_MORA}
 * HISTORICA (de antes del retiro) se sigue pudiendo pagar y entra al pozo, con su propio tipo de transaccion para que el
 * tablero de intereses por mora lo siga contando. Un evento sin {@code tipo} (anterior al campo) es un aporte, como
 * siempre.
 */
record DestinoDelCobro(String tipoTransaccion, String glosa) {

    /** La cuenta logica del plan de cuentas donde se asienta lo que entra al pozo de los grupos. */
    static final String CUENTA_LOGICA = "SALDO_GRUPOS";

    /** Como se nombra en un rechazo. */
    static final String BILLETERA = "La billetera del grupo";

    /** El valor del campo {@code destino} de {@code aporte_aplicado}: se conserva por compatibilidad, ya solo existe uno. */
    static final String DESTINO_DEL_EVENTO = "GRUPO";

    /** El tipo de obligacion historica que NO es una cuota. */
    static final String RECARGO_MORA = "RECARGO_MORA";

    private static final DestinoDelCobro APORTE = new DestinoDelCobro("APORTE_A_GRUPO", "Aporte cobrado, pago ");
    private static final DestinoDelCobro RECARGO =
            new DestinoDelCobro("RECARGO_MORA", "Recargo por mora cobrado, pago ");

    static DestinoDelCobro de(Optional<String> tipoDeObligacion) {
        return tipoDeObligacion.filter(RECARGO_MORA::equals).isPresent() ? RECARGO : APORTE;
    }
}
