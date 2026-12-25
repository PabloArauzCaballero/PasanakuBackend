package bo.aportaya.erp.aplicacion;

import bo.aportaya.erp.aplicacion.CU103FacturaDeProveedor.EntradaPago;
import bo.aportaya.erp.infraestructura.ComprasRepositorio.Factura;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.math.BigDecimal;
import java.util.UUID;

/** CU-103 · Lo que un pago tiene que cumplir contra su factura, ya bloqueada. La base repite cada control. */
final class ControlesDelPago {

    private ControlesDelPago() {}

    static void comprobar(Factura factura, EntradaPago entrada, UUID autorizadoPor) {
        // AP-CU103-02 · R-CTB-05. Se comprueba aca para poder explicarlo; la base lo
        // frena igual con fn_ctb_segregacion_pago.
        if (factura.aprobadaPor() == null) {
            throw new ErrorDeNegocio(CodigoError.de(103, 2), "La factura no esta aprobada: no se puede pagar.");
        }
        if (factura.aprobadaPor().equals(autorizadoPor)) {
            throw new ErrorDeNegocio(
                    CodigoError.de(103, 2), "Quien aprobo la factura no puede ademas autorizar su pago (R-CTB-05).");
        }

        // AP-CU103-07 · R-CTB-12: el saldo solo tiene sentido en la moneda de la factura.
        if (!factura.moneda().equals(entrada.moneda())) {
            throw new ErrorDeNegocio(
                    CodigoError.de(103, 7),
                    "La factura es en %s: no se paga en %s.".formatted(factura.moneda(), entrada.moneda()));
        }

        BigDecimal pagadoNuevo = factura.montoPagado().add(entrada.monto());
        // AP-CU103-08 · R-CTB-04: el saldo nunca queda negativo.
        if (pagadoNuevo.compareTo(factura.monto()) > 0) {
            throw new ErrorDeNegocio(
                    CodigoError.de(103, 4),
                    "El pago (%s) excede el saldo pendiente (%s)."
                            .formatted(
                                    entrada.monto().toPlainString(),
                                    factura.monto()
                                            .subtract(factura.montoPagado())
                                            .toPlainString()));
        }
    }
}
