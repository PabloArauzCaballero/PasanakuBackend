package bo.aportaya.aportes.web;

import bo.aportaya.aportes.aplicacion.ReembolsosPendientes.Fila;
import bo.aportaya.aportes.aplicacion.ReembolsosPendientes.Pagina;
import bo.aportaya.aportes.web.generado.modelo.PaginaDeReembolsosPendientes;
import bo.aportaya.aportes.web.generado.modelo.ReembolsoPendiente;

/** CU-19 · de la lectura de pendientes al contrato. No decide nada. */
final class MapeoDeReembolsosPendientes {

    private MapeoDeReembolsosPendientes() {}

    static PaginaDeReembolsosPendientes pagina(Pagina p) {
        var salida = new PaginaDeReembolsosPendientes();
        salida.setItems(
                p.items().stream().map(MapeoDeReembolsosPendientes::fila).toList());
        if (p.hayMas()) {
            var ultima = p.items().getLast().pendiente();
            salida.setProximoDespuesDe(ultima.solicitadoEn());
            salida.setProximoDespuesDeId(ultima.reembolsoId());
        }
        return salida;
    }

    private static ReembolsoPendiente fila(Fila f) {
        var p = f.pendiente();
        var r = new ReembolsoPendiente();
        r.setReembolsoId(p.reembolsoId());
        r.setPagoId(p.pagoId());
        r.setMotivo(ReembolsoPendiente.MotivoEnum.fromValue(p.motivo()));
        r.setSolicitadoPor(p.solicitadoPor());
        r.setSolicitadoEn(p.solicitadoEn());
        r.setMonto(p.monto().toString());
        r.setMoneda(ReembolsoPendiente.MonedaEnum.fromValue(p.monto().moneda().name()));
        r.setMontoDelPago(p.montoDelPago().toString());
        r.setOtrosReembolsos(f.otros().toString());
        r.setQueda(f.queda().toString());
        if (f.loPidio()) {
            r.setImpedimento(ReembolsoPendiente.ImpedimentoEnum.LA_PEDISTE);
        } else if (f.loPago()) {
            r.setImpedimento(ReembolsoPendiente.ImpedimentoEnum.TENES_PARTE);
        } else if (!f.canalAdmitido()) {
            r.setImpedimento(ReembolsoPendiente.ImpedimentoEnum.CANAL_SIN_REEMBOLSO);
        }
        return r;
    }
}
