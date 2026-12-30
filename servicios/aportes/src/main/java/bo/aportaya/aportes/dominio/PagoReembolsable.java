package bo.aportaya.aportes.dominio;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;

/**
 * AP-CU19-01 · que pago se puede reembolsar: solo uno vigente ({@code ACREDITADO} o {@code CONCILIADO}). Un pago sin
 * conciliar todavia no entro; uno {@code REVERSADO} ya devolvio la plata por otro camino (reversa CU-14 o compensacion,
 * R8-23). La misma regla va tambien en la precondicion de las escrituras de {@code PagoRepositorio}.
 */
public final class PagoReembolsable {

    private PagoReembolsable() {}

    /** El rechazo cuando el pago dejo de estar vigente porque fue reversado. */
    public static ErrorDeNegocio reversado() {
        return new ErrorDeNegocio(CodigoError.de(19, 1), "Ese pago fue REVERSADO: ya no se puede reembolsar.");
    }

    /** R8-27 · la reversa de su transaccion no se aplico aca, pero la plata ya volvio a la billetera en nucleo. */
    public static ErrorDeNegocio devueltoEnLaBilletera() {
        return new ErrorDeNegocio(
                CodigoError.de(19, 1),
                "La plata de ese pago ya volvio a la billetera (reversa pendiente de revision): no se puede reembolsar.");
    }

    /** R-BIL-51 · la persona se fue del grupo y esa cuota vuelve (o ya volvio) con el reparto del cierre. */
    public static ErrorDeNegocio devueltoAlTerminarElGrupo() {
        return new ErrorDeNegocio(
                CodigoError.de(19, 7),
                "Esa cuota se devuelve con el reparto al terminar el grupo: no se puede reembolsar aparte.");
    }

    /** R-BIL-51 · esa cuota quedo como restitucion (CU-245): no se le ha pagado, y tampoco se pide por aca. */
    public static ErrorDeNegocio conDevolucionPendiente() {
        return new ErrorDeNegocio(
                CodigoError.de(19, 7),
                "La devolucion de esa cuota esta pendiente y todavia no se pago: no se puede reembolsar aparte.");
    }

    public static void exigir(String estadoVigente) {
        if ("REVERSADO".equals(estadoVigente)) {
            throw reversado();
        }
        if (!"ACREDITADO".equals(estadoVigente) && !"CONCILIADO".equals(estadoVigente)) {
            throw new ErrorDeNegocio(
                    CodigoError.de(19, 1), "Ese pago esta " + estadoVigente + ": todavia no se puede reembolsar.");
        }
    }
}
