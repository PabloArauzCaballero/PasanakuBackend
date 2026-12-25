package bo.aportaya.publicidad.aplicacion;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;

/**
 * El 422 de una compra que la billetera no dejo hacer, a partir del motivo con que quedo cerrada. La primera respuesta y
 * la de un reintento con la misma clave salen de aca: son la misma.
 */
final class RechazoDeCompra {

    /** Nucleo nunca contesto si aparto el saldo, y la compra se cerro por tiempo. */
    static final String SIN_RESPUESTA = "SIN_RESPUESTA";

    private RechazoDeCompra() {}

    static ErrorDeNegocio por(String motivo) {
        return switch (motivo) {
            case "SALDO_INSUFICIENTE" ->
                new ErrorDeNegocio(CodigoError.de(139, 4), "No te alcanza el saldo disponible para esta compra.");
            // Los dos codigos de nucleo viajan tal cual: la app ya los distingue en sus otras operaciones.
            case "SIN_CONFIRMACION" ->
                new ErrorDeNegocio(CodigoError.de(13, 12), "Confirma la compra con tu segundo factor.");
            case "CONFIRMACION_INVALIDA" ->
                new ErrorDeNegocio(
                        CodigoError.de(13, 13), "Esa confirmacion ya no sirve para esta compra. Confirmala de nuevo.");
            default -> new ErrorDeNegocio(CodigoError.de(139, 10), "Tu billetera no permitio esta compra.");
        };
    }
}
