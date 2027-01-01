package bo.aportaya.aportes.web;

import bo.aportaya.aportes.aplicacion.ConsultarObligacionesPorVencer.Pagina;
import bo.aportaya.aportes.web.generado.modelo.ObligacionPorVencer;
import bo.aportaya.aportes.web.generado.modelo.PaginaDeObligacionesPorVencer;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;

/** Del dominio al contrato: exactamente los campos declarados. */
final class MapeoDeObligacionesPorVencer {

    private MapeoDeObligacionesPorVencer() {}

    static PaginaDeObligacionesPorVencer de(Pagina pagina) {
        var salida = new PaginaDeObligacionesPorVencer();
        salida.setObligaciones(pagina.obligaciones().stream()
                .map(o -> {
                    var x = new ObligacionPorVencer();
                    x.setObligacionId(o.obligacionId());
                    x.setGrupoId(o.grupoId());
                    x.setParticipanteId(o.participanteId());
                    x.setSaldoPendiente(
                            MapeoDeAportes.dinero(Dinero.de(o.saldo(), Moneda.valueOf(o.moneda()))));
                    x.setFechaLimitePago(o.vence());
                    return x;
                })
                .toList());
        pagina.siguiente().ifPresent(c -> {
            salida.setProximoDespuesDe(c.vencimiento());
            salida.setProximoDespuesDeId(c.id());
        });
        return salida;
    }
}
