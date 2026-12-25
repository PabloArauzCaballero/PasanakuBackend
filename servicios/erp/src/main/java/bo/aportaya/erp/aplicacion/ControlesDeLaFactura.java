package bo.aportaya.erp.aplicacion;

import bo.aportaya.erp.dominio.ImporteDeCompra;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;

/** CU-103 · lo que se mira de una factura antes de guardarla, y como se explica lo que rechaza la base. */
final class ControlesDeLaFactura {

    private ControlesDeLaFactura() {}

    static void comprobar(CU103FacturaDeProveedor.EntradaFactura entrada) {
        // R-CTB-15: la aprueba otra persona, con aprobarFacturaDeProveedor.
        if (entrada.aprobar()) {
            throw new ErrorDeNegocio(
                    CodigoError.de(103, 8),
                    "Quien carga una factura no la aprueba: la tiene que aprobar otra persona.");
        }
        ImporteDeCompra.motivoDeRechazo(entrada.monto(), entrada.moneda()).ifPresent(motivo -> {
            throw new ErrorDeNegocio(CodigoError.de(103, 10), motivo);
        });
        if (entrada.ivaDeclarado() != null
                && (entrada.ivaDeclarado().signum() < 0
                        || entrada.ivaDeclarado().compareTo(entrada.monto()) >= 0
                        || entrada.ivaDeclarado().stripTrailingZeros().scale() > 2)) {
            throw new ErrorDeNegocio(
                    CodigoError.de(103, 13),
                    "El IVA que dice la factura va con dos decimales y es menor que su total.");
        }
        if (entrada.vencimiento().isBefore(entrada.emision())) {
            throw new ErrorDeNegocio(CodigoError.de(103, 3), "Una factura no puede vencer antes de emitirse.");
        }
    }

    static ErrorDeNegocio explicar(RuntimeException e, String numeroFactura) {
        if (String.valueOf(e.getMessage()).contains("fk_factura_proveedor_cuenta_gasto_id")) {
            return new ErrorDeNegocio(CodigoError.de(103, 3), "Esa cuenta de gasto no existe.");
        }
        // uq_factura_proveedor_numero: la misma factura cargada dos veces se paga dos veces.
        return new ErrorDeNegocio(
                CodigoError.de(103, 3), "Ese proveedor ya tiene registrada la factura " + numeroFactura + ".");
    }
}
