package bo.aportaya.erp.aplicacion;

import bo.aportaya.erp.aplicacion.CU103FacturaDeProveedor.EntradaFactura;
import bo.aportaya.erp.infraestructura.OrdenesDeCompraRepositorio;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.math.BigDecimal;
import org.jooq.DSLContext;

/** CU-103 · Lo que una factura tiene que cumplir contra la orden que cita. */
final class TopeDeLaOrden {

    private TopeDeLaOrden() {}

    /**
     * R-CTB-13: la factura es del proveedor de la orden, en su moneda, y con las anteriores no supera lo aprobado. Comparar
     * cada factura por separado dejaba pasar dos de X contra una orden aprobada por X.
     */
    static void comprobar(OrdenesDeCompraRepositorio ordenes, DSLContext dsl, EntradaFactura entrada) {
        var orden = ordenes.ordenBloqueada(dsl, entrada.ordenCompraId())
                .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(103, 3), "Esa orden no existe."));
        if (orden.aprobadaPor() == null) {
            throw new ErrorDeNegocio(CodigoError.de(103, 3), "La orden de compra citada no esta aprobada.");
        }
        if (!orden.terceroId().equals(entrada.terceroId())) {
            throw new ErrorDeNegocio(CodigoError.de(103, 3), "Esa orden de compra es de otro proveedor.");
        }
        if (!orden.moneda().equals(entrada.moneda())) {
            throw new ErrorDeNegocio(
                    CodigoError.de(103, 7),
                    "La orden es en %s y la factura en %s.".formatted(orden.moneda(), entrada.moneda()));
        }
        BigDecimal disponible = orden.montoTotal().subtract(ordenes.facturadoDeLaOrden(dsl, orden.id()));
        if (entrada.monto().compareTo(disponible) > 0) {
            throw new ErrorDeNegocio(
                    CodigoError.de(103, 4),
                    "La factura (%s) excede lo que queda por facturar de la orden (%s)."
                            .formatted(entrada.monto().toPlainString(), disponible.toPlainString()));
        }
    }
}
