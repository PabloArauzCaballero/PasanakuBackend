package bo.aportaya.nucleofinanciero.web;

import bo.aportaya.nucleofinanciero.aplicacion.PedirReversoDesdeElLibro;
import bo.aportaya.nucleofinanciero.aplicacion.SolicitudesDeReverso.Fila;
import bo.aportaya.nucleofinanciero.aplicacion.SolicitudesDeReverso.Pagina;
import bo.aportaya.nucleofinanciero.web.generado.modelo.Dinero;
import bo.aportaya.nucleofinanciero.web.generado.modelo.EstadoDeSolicitudDeReverso;
import bo.aportaya.nucleofinanciero.web.generado.modelo.PaginaDeSolicitudesDeReverso;
import bo.aportaya.nucleofinanciero.web.generado.modelo.PedidoDeReverso;
import bo.aportaya.nucleofinanciero.web.generado.modelo.SolicitudDeReverso;
import bo.aportaya.nucleofinanciero.web.generado.modelo.TipoDeMovimiento;

/** CU-14 · de lo que se leyo de los reversos al contrato. No decide nada. */
final class MapeoDeSolicitudesDeReverso {

    private MapeoDeSolicitudesDeReverso() {}

    static PaginaDeSolicitudesDeReverso pagina(Pagina p) {
        var salida = new PaginaDeSolicitudesDeReverso();
        salida.setItems(
                p.items().stream().map(MapeoDeSolicitudesDeReverso::fila).toList());
        if (p.hayMas()) {
            var ultima = p.items().getLast().solicitud();
            salida.setProximoAntesDe(ultima.solicitadaEn());
            salida.setProximoAntesDeId(ultima.id());
        }
        return salida;
    }

    static PedidoDeReverso pedido(PedirReversoDesdeElLibro.Pedido p) {
        var salida = new PedidoDeReverso();
        salida.setTransaccionOriginalId(p.transaccionOriginalId());
        p.impedimento()
                .map(i -> PedidoDeReverso.ImpedimentoEnum.fromValue(i.name()))
                .ifPresent(salida::setImpedimento);
        return salida;
    }

    private static SolicitudDeReverso fila(Fila f) {
        var s = f.solicitud();
        var r = new SolicitudDeReverso();
        r.setId(s.id());
        r.setTransaccionOriginalId(s.transaccionOriginalId());
        r.setTipoDeTransaccion(TipoDeMovimiento.fromValue(s.tipoDeTransaccion()));
        s.obligacionId().ifPresent(r::setObligacionId);
        r.setTipo(SolicitudDeReverso.TipoEnum.fromValue(s.tipo()));
        r.setMotivo(s.motivo());
        var importe = new Dinero();
        importe.setMonto(s.importe().toString());
        importe.setMoneda(Dinero.MonedaEnum.fromValue(s.importe().moneda().name()));
        r.setImporte(importe);
        r.setEstado(EstadoDeSolicitudDeReverso.fromValue(s.estado()));
        s.solicitadaPor().ifPresent(r::setSolicitadaPor);
        r.setSolicitadaEn(s.solicitadaEn());
        s.resueltaPor().ifPresent(r::setResueltaPor);
        s.resueltaEn().ifPresent(r::setResueltaEn);
        s.motivoRechazo().ifPresent(r::setMotivoRechazo);
        s.transaccionReversoId().ifPresent(r::setTransaccionReversoId);
        r.setRestitucionPendiente(s.restitucionPendiente());
        f.impedimento()
                .map(i -> SolicitudDeReverso.ImpedimentoEnum.fromValue(i.name()))
                .ifPresent(r::setImpedimento);
        return r;
    }
}
