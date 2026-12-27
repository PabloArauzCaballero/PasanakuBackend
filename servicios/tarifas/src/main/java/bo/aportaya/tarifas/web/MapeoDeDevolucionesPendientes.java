package bo.aportaya.tarifas.web;

import bo.aportaya.tarifas.aplicacion.DevolucionParaElReclamo.Hallada;
import bo.aportaya.tarifas.aplicacion.DevolucionesPendientes.Fila;
import bo.aportaya.tarifas.aplicacion.DevolucionesPendientes.Pagina;
import bo.aportaya.tarifas.web.generado.modelo.DevolucionDeUnReclamo;
import bo.aportaya.tarifas.web.generado.modelo.DevolucionPendiente;
import bo.aportaya.tarifas.web.generado.modelo.PaginaDeDevolucionesPendientes;

/** CU-33 · de la lectura de pendientes al contrato. No decide nada. */
final class MapeoDeDevolucionesPendientes {

    private MapeoDeDevolucionesPendientes() {}

    static PaginaDeDevolucionesPendientes pagina(Pagina p) {
        var salida = new PaginaDeDevolucionesPendientes();
        salida.setItems(
                p.items().stream().map(MapeoDeDevolucionesPendientes::fila).toList());
        if (p.hayMas()) {
            var ultima = p.items().getLast().pendiente();
            salida.setProximoDespuesDe(ultima.solicitadaEn());
            salida.setProximoDespuesDeId(ultima.devolucionId());
        }
        return salida;
    }

    static DevolucionDeUnReclamo deUnReclamo(Hallada d) {
        var r = new DevolucionDeUnReclamo();
        r.setDevolucionId(d.devolucionId());
        r.setReclamoId(d.reclamoId());
        r.setUsuarioId(d.usuarioId());
        r.setMonto(MapeoDeTarifas.dinero(d.monto()));
        r.setEstado(DevolucionDeUnReclamo.EstadoEnum.fromValue(d.estado()));
        return r;
    }

    private static DevolucionPendiente fila(Fila f) {
        var p = f.pendiente();
        var r = new DevolucionPendiente();
        r.setDevolucionId(p.devolucionId());
        r.setDevengoId(p.devengoId());
        r.setMotivo(DevolucionPendiente.MotivoEnum.fromValue(p.motivo()));
        r.setDetalle(p.detalle());
        r.setForma(DevolucionPendiente.FormaEnum.fromValue(p.forma()));
        r.setSolicitadaPor(p.solicitadaPor());
        r.setReclamoId(p.reclamoId());
        r.setSolicitadaEn(p.solicitadaEn());
        r.setMonto(p.monto().toString());
        r.setMoneda(DevolucionPendiente.MonedaEnum.fromValue(p.monto().moneda().name()));
        r.setCobrado(f.cobrado().toString());
        r.setYaDevuelto(f.yaDevuelto().toString());
        r.setQueda(f.queda().toString());
        r.setImpedimento(f.impedimento()
                .map(i -> DevolucionPendiente.ImpedimentoEnum.fromValue(i.name()))
                .orElse(null));
        return r;
    }
}
