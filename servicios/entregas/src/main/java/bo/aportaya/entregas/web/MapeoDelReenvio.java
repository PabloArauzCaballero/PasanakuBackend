package bo.aportaya.entregas.web;

import bo.aportaya.entregas.aplicacion.ReenviarEntregaRechazada;
import bo.aportaya.entregas.web.generado.modelo.CuentaDestinoDelReenvio;
import bo.aportaya.entregas.web.generado.modelo.EstadoDelReenvio;
import bo.aportaya.entregas.web.generado.modelo.OrdenPorDocumentar;
import bo.aportaya.entregas.web.generado.modelo.PedidoDeReenvio;

/** El estado de un reenvio, como lo dice el contrato. */
final class MapeoDelReenvio {

    private MapeoDelReenvio() {}

    static EstadoDelReenvio aSalida(ReenviarEntregaRechazada.Estado e) {
        var salida = new EstadoDelReenvio();
        salida.setOrdenId(e.ordenId());
        salida.setEntregaId(e.entregaId());
        salida.setMonto(MapeoDeEntregas.dinero(e.monto()));
        if (e.impedimento() != null) {
            salida.setImpedimento(
                    EstadoDelReenvio.ImpedimentoEnum.fromValue(e.impedimento().name()));
        }
        salida.setOrdenesPorDocumentar(e.porDocumentar().stream()
                .map(o -> {
                    var r = new OrdenPorDocumentar();
                    r.setOrdenId(o.id());
                    r.setCreadaEn(o.creadaEn());
                    var c = o.constancia();
                    if (c != null) {
                        r.setReferencia(c.referencia());
                        r.setFecha(c.fecha());
                        r.setCargadaPor(c.cargadaPor());
                        r.setCargadaEn(c.cargadaEn());
                    }
                    return r;
                })
                .toList());
        var p = e.pedido();
        if (p != null) {
            var pedido = new PedidoDeReenvio();
            pedido.setPedidoId(p.id());
            pedido.setPedidoPor(p.por());
            pedido.setPedidoEn(p.en());
            salida.setPedido(pedido);
        }
        salida.setOrdenNuevaId(e.ordenNueva());
        var d = e.destino();
        if (d != null) {
            var cuenta = new CuentaDestinoDelReenvio();
            cuenta.setCuentaId(d.cuentaId());
            cuenta.setBanco(d.banco());
            cuenta.setNumeroEnmascarado(d.numeroEnmascarado());
            cuenta.setYaRechazoUnEnvio(d.yaRechazo());
            salida.setCuentaDestino(cuenta);
        }
        return salida;
    }
}
