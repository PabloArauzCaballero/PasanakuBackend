package bo.aportaya.nucleofinanciero.web;

import bo.aportaya.nucleofinanciero.aplicacion.ReversosPendientes.Fila;
import bo.aportaya.nucleofinanciero.aplicacion.ReversosPendientes.Pagina;
import bo.aportaya.nucleofinanciero.web.generado.modelo.LineaDelContraAsiento;
import bo.aportaya.nucleofinanciero.web.generado.modelo.PaginaDeReversosPendientes;
import bo.aportaya.nucleofinanciero.web.generado.modelo.ReversoPendiente;

/** CU-14 · de la lectura de pendientes al contrato. No decide nada. */
final class MapeoDeReversosPendientes {

    private MapeoDeReversosPendientes() {}

    static PaginaDeReversosPendientes pagina(Pagina p) {
        var salida = new PaginaDeReversosPendientes();
        salida.setItems(p.items().stream().map(MapeoDeReversosPendientes::fila).toList());
        if (p.hayMas()) {
            var ultima = p.items().getLast().pendiente();
            salida.setProximoDespuesDe(ultima.solicitadaEn());
            salida.setProximoDespuesDeId(ultima.solicitudId());
        }
        return salida;
    }

    private static ReversoPendiente fila(Fila f) {
        var p = f.pendiente();
        var r = new ReversoPendiente();
        r.setSolicitudId(p.solicitudId());
        r.setTransaccionOriginalId(p.transaccionOriginalId());
        r.setTipoDeTransaccion(p.tipoDeTransaccion());
        r.setOcurridaEn(p.ocurridaEn());
        r.setTipo(ReversoPendiente.TipoEnum.fromValue(p.tipo()));
        r.setMotivo(p.motivo());
        r.setSolicitadaPor(p.solicitadaPor());
        r.setSolicitadaEn(p.solicitadaEn());
        r.setMonto(p.monto().toString());
        r.setMoneda(ReversoPendiente.MonedaEnum.fromValue(p.monto().moneda().name()));
        r.setYaDevuelto(f.yaDevuelto().toString());
        r.setQueda(f.queda().toString());
        r.setDejaRestitucion(f.dejaRestitucion());
        r.setImpedimento(f.impedimento()
                .map(i -> ReversoPendiente.ImpedimentoEnum.fromValue(i.name()))
                .orElse(null));
        r.setContraAsiento(f.contraAsiento().stream()
                .map(l -> new LineaDelContraAsiento(
                        l.cuentaCodigo(),
                        l.cuentaNombre(),
                        l.debe().toString(),
                        l.haber().toString()))
                .toList());
        return r;
    }
}
