package bo.aportaya.erp.web;

import bo.aportaya.erp.aplicacion.CU103FacturaDeProveedor;
import bo.aportaya.erp.web.generado.modelo.EntradaFactura;
import bo.aportaya.erp.web.generado.modelo.EntradaPago;
import bo.aportaya.erp.web.generado.modelo.SalidaFactura;
import java.math.BigDecimal;

/** Entre el contrato y CU-103. */
final class MapeoDeFacturas {

    private MapeoDeFacturas() {}

    static CU103FacturaDeProveedor.EntradaFactura factura(EntradaFactura cuerpo) {
        return new CU103FacturaDeProveedor.EntradaFactura(
                cuerpo.getTerceroComercialId(),
                cuerpo.getOrdenCompraId(),
                cuerpo.getCentroCostoId(),
                cuerpo.getNumeroFactura(),
                cuerpo.getFechaEmision(),
                cuerpo.getFechaVencimiento(),
                new BigDecimal(cuerpo.getMonto()),
                cuerpo.getMoneda().getValue(),
                cuerpo.getCuentaGastoId(),
                Boolean.TRUE.equals(cuerpo.getAprobar()));
    }

    static CU103FacturaDeProveedor.EntradaPago pago(
            java.util.UUID facturaId, java.util.UUID claveIdempotencia, EntradaPago cuerpo) {
        return new CU103FacturaDeProveedor.EntradaPago(
                facturaId,
                new BigDecimal(cuerpo.getMonto()),
                cuerpo.getMoneda().getValue(),
                cuerpo.getFormaPago().getValue(),
                cuerpo.getNumeroComprobante(),
                claveIdempotencia);
    }

    /**
     * La factura, con {@code asientoContableId} nulo.
     *
     * <p>No es un olvido: el asiento lo escribe {@code nucleo-financiero} al consumir el
     * evento (invariante 12), y {@code factura_proveedor} es append-only, asi que la
     * fila no lo va a tener nunca. El contrato lo declara nulable por eso.
     */
    static SalidaFactura factura(CU103FacturaDeProveedor.SalidaFactura salida) {
        var respuesta = new SalidaFactura();
        respuesta.setFacturaProveedorId(salida.facturaId());
        respuesta.setEstado(SalidaFactura.EstadoEnum.fromValue(salida.estado()));
        respuesta.setMonto(MapeoDeErp.monto(salida.monto()));
        respuesta.setMontoPagado(MapeoDeErp.monto(salida.montoPagado()));
        respuesta.setSaldoPendiente(MapeoDeErp.monto(salida.saldoPendiente()));
        return respuesta;
    }
}
