package bo.aportaya.erp.web;

import bo.aportaya.erp.aplicacion.CU210AnularDocumento;
import bo.aportaya.erp.web.generado.modelo.AnulacionPendiente;
import bo.aportaya.erp.web.generado.modelo.PaginaDeAnulaciones;
import bo.aportaya.erp.web.generado.modelo.PagoDeFactura;
import bo.aportaya.erp.web.generado.modelo.PagosDeFactura;
import java.util.List;

/** De los registros de CU-210 al contrato. */
final class MapeoDeAnulaciones {

    private MapeoDeAnulaciones() {}

    static PaginaDeAnulaciones pagina(CU210AnularDocumento.Pagina pagina) {
        return new PaginaDeAnulaciones()
                .items(pagina.items().stream()
                        .map(a -> new AnulacionPendiente()
                                .anulacionId(a.anulacionId())
                                .documentoTipo(AnulacionPendiente.DocumentoTipoEnum.fromValue(
                                        a.tipo().name()))
                                .documentoId(a.documentoId())
                                .numero(a.numero().orElse(null))
                                .terceroRazonSocial(a.terceroRazonSocial().orElse(null))
                                .monto(MapeoDeListados.dinero(a.monto()))
                                .motivo(a.motivo())
                                .caso(a.caso().map(Enum::name).orElse(null))
                                .solicitadaEn(a.solicitadaEn())
                                .pedidaPorLaSesion(a.pedidaPorLaSesion()))
                        .toList())
                .hayMas(pagina.hayMas());
    }

    static PagosDeFactura pagos(List<CU210AnularDocumento.PagoDeFactura> pagos) {
        return new PagosDeFactura()
                .items(pagos.stream()
                        .map(p -> new PagoDeFactura()
                                .pagoId(p.pagoId())
                                .monto(MapeoDeListados.dinero(p.monto()))
                                .formaPago(p.formaPago())
                                .numeroComprobante(p.numeroComprobante().orElse(null))
                                .fechaPago(p.fecha())
                                .estado(PagoDeFactura.EstadoEnum.fromValue(p.estado()))
                                .asientoContableId(p.asientoContableId().orElse(null))
                                .anulacionSinAsentar(p.anulacionSinAsentar()))
                        .toList());
    }
}
