package bo.aportaya.aportes.web;

import bo.aportaya.aportes.aplicacion.CU21PagarConSaldo;
import bo.aportaya.aportes.aplicacion.ListarReembolsos.Pagina;
import bo.aportaya.aportes.dominio.ReembolsoPedido;
import bo.aportaya.aportes.web.generado.modelo.EstadoDeReembolso;
import bo.aportaya.aportes.web.generado.modelo.PaginaDeReembolsos;
import bo.aportaya.aportes.web.generado.modelo.ReembolsoEnLista;

/** CU-19 · del listado de reembolsos al contrato. No decide nada. */
final class MapeoDeReembolsos {

    private MapeoDeReembolsos() {}

    static PaginaDeReembolsos pagina(Pagina p) {
        var salida = new PaginaDeReembolsos();
        salida.setItems(p.items().stream().map(MapeoDeReembolsos::fila).toList());
        if (p.hayMas()) {
            var ultimo = p.items().getLast();
            salida.setProximoAntesDe(ultimo.solicitadoEn());
            salida.setProximoAntesDeId(ultimo.reembolsoId());
        }
        return salida;
    }

    private static ReembolsoEnLista fila(ReembolsoPedido p) {
        var r = new ReembolsoEnLista();
        r.setReembolsoId(p.reembolsoId());
        r.setPagoId(p.pagoId());
        r.setObligacionId(p.obligacionId());
        r.setMotivo(ReembolsoEnLista.MotivoEnum.fromValue(p.motivo()));
        r.setMonto(p.monto().toString());
        r.setMoneda(ReembolsoEnLista.MonedaEnum.fromValue(p.monto().moneda().name()));
        r.setEstado(EstadoDeReembolso.fromValue(p.estado()));
        r.setSolicitadoPor(p.solicitadoPor());
        r.setSolicitadoEn(p.solicitadoEn());
        p.resueltoPor().ifPresent(r::setResueltoPor);
        p.resueltoEn().ifPresent(r::setResueltoEn);
        p.motivoRechazo().ifPresent(r::setMotivoRechazo);
        r.setPorLaBilletera(CU21PagarConSaldo.CANAL_SALDO.equals(p.canal()));
        return r;
    }
}
