package bo.aportaya.tarifas.dominio;

import bo.aportaya.plataforma.dominio.Dinero;
import java.math.RoundingMode;

/**
 * El IVA de una nota de credito: la parte del IVA DE LA FACTURA que corresponde a lo devuelto, con el metodo con que se cobro.
 * Se calcula sobre lo acumulado: las notas parciales suman exactamente el IVA facturado, sin perder el centavo.
 */
public final class IvaDeLaNota {

    private IvaDeLaNota() {}

    public static Dinero de(Dinero ivaFacturado, Dinero totalFacturado, Dinero devueltoAntes, Dinero devolucion) {
        return acumulado(ivaFacturado, totalFacturado, devueltoAntes.mas(devolucion))
                .menos(acumulado(ivaFacturado, totalFacturado, devueltoAntes));
    }

    private static Dinero acumulado(Dinero iva, Dinero total, Dinero devuelto) {
        return Dinero.de(
                iva.monto().multiply(devuelto.monto()).divide(total.monto(), 2, RoundingMode.HALF_UP), iva.moneda());
    }
}
