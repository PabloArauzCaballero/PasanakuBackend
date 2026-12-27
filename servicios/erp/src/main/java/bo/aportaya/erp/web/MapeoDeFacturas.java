package bo.aportaya.erp.web;

import bo.aportaya.erp.aplicacion.CU102ReconfirmarAutor;
import bo.aportaya.erp.aplicacion.CU103FacturaDeProveedor;
import bo.aportaya.erp.aplicacion.CU211FijarTopeDeCompra;
import bo.aportaya.erp.web.generado.modelo.DocumentoSinAutor;
import bo.aportaya.erp.web.generado.modelo.EntradaFactura;
import bo.aportaya.erp.web.generado.modelo.EntradaPago;
import bo.aportaya.erp.web.generado.modelo.PaginaDeDocumentosSinAutor;
import bo.aportaya.erp.web.generado.modelo.SalidaFactura;
import bo.aportaya.erp.web.generado.modelo.TipoDeDocumento;
import bo.aportaya.erp.web.generado.modelo.TopeDeCompra;
import bo.aportaya.erp.web.generado.modelo.TopesDeCompra;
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
                Boolean.TRUE.equals(cuerpo.getAprobar()),
                cuerpo.getIvaDeclarado() == null ? null : new BigDecimal(cuerpo.getIvaDeclarado()));
    }

    static CU103FacturaDeProveedor.EntradaPago pago(
            java.util.UUID facturaId, java.util.UUID claveIdempotencia, EntradaPago cuerpo) {
        return new CU103FacturaDeProveedor.EntradaPago(
                facturaId,
                new BigDecimal(cuerpo.getMonto()),
                cuerpo.getMoneda().getValue(),
                cuerpo.getFormaPago().getValue(),
                cuerpo.getNumeroComprobante(),
                claveIdempotencia,
                Boolean.TRUE.equals(cuerpo.getCorrigeAlAnulado()));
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
        respuesta.setEsperaSegundaAprobacion(salida.esperaSegundaAprobacion());
        return respuesta;
    }

    static CU102ReconfirmarAutor.Tipo tipo(TipoDeDocumento tipo) {
        return CU102ReconfirmarAutor.Tipo.valueOf(tipo.getValue());
    }

    static PaginaDeDocumentosSinAutor sinAutor(CU102ReconfirmarAutor.Pagina pagina) {
        return new PaginaDeDocumentosSinAutor()
                .items(pagina.items().stream()
                        .map(d -> new DocumentoSinAutor()
                                .documentoTipo(
                                        TipoDeDocumento.fromValue(d.tipo().name()))
                                .documentoId(d.id())
                                .referencia(d.referencia().orElse(null))
                                .terceroRazonSocial(d.razonSocial()))
                        .toList())
                .hayMas(pagina.hayMas());
    }

    static TopesDeCompra topes(CU211FijarTopeDeCompra.Topes topes) {
        return new TopesDeCompra()
                .vigente(topes.vigente().map(MapeoDeErp::monto).orElse(null))
                .moneda(topes.moneda())
                .ultimos(topes.ultimos().stream()
                        .map(t -> new TopeDeCompra()
                                .topeId(t.id())
                                .monto(MapeoDeErp.monto(t.monto()))
                                .vigenteDesde(t.vigenteDesde())
                                .estado(TopeDeCompra.EstadoEnum.fromValue(t.estado()))
                                .motivo(t.motivo())
                                .propuestoEn(t.propuestoEn())
                                .propuestoPorLaSesion(t.propuestoPorLaSesion())
                                .cancelaTopeId(t.cancelaA().orElse(null)))
                        .toList());
    }
}
