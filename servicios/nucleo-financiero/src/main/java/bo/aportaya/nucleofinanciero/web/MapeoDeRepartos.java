package bo.aportaya.nucleofinanciero.web;

import bo.aportaya.nucleofinanciero.aplicacion.ConsultarRepartos;
import bo.aportaya.nucleofinanciero.dominio.PagoDeReparto;
import bo.aportaya.nucleofinanciero.web.generado.modelo.CierrePorRevisar;
import bo.aportaya.nucleofinanciero.web.generado.modelo.PaginaDeCierresPorRevisar;
import bo.aportaya.nucleofinanciero.web.generado.modelo.PaginaDeRepartos;
import bo.aportaya.nucleofinanciero.web.generado.modelo.Reparto;

/** CU-215 · del pago anotado al contrato. Quien lo recibe solo viaja en la lista de Tesoreria (regla 96.5.3). */
final class MapeoDeRepartos {

    private MapeoDeRepartos() {}

    static PaginaDeRepartos pagina(ConsultarRepartos.Pagina pagina, boolean conPersona) {
        var salida = new PaginaDeRepartos();
        salida.setItems(pagina.items().stream().map(p -> reparto(p, conPersona)).toList());
        pagina.proximo().ifPresent(salida::setProximo);
        return salida;
    }

    static PaginaDeCierresPorRevisar cierres(ConsultarRepartos.PaginaDeCierres pagina) {
        var salida = new PaginaDeCierresPorRevisar();
        salida.setItems(pagina.items().stream()
                .map(c -> {
                    var x = new CierrePorRevisar();
                    x.setCierreId(c.id());
                    x.setGrupoId(c.grupoId());
                    x.setMotivo(CierrePorRevisar.MotivoEnum.fromValue(c.motivo().name()));
                    if (!c.queda().esCero()) {
                        x.setQueda(MapeoDeBilletera.dinero(c.queda()));
                    }
                    x.setRecibidoEn(c.recibidoEn());
                    return x;
                })
                .toList());
        pagina.proximo().ifPresent(salida::setProximo);
        return salida;
    }

    private static Reparto reparto(PagoDeReparto p, boolean conPersona) {
        var r = new Reparto();
        r.setRepartoId(p.id());
        r.setGrupoId(p.grupoId());
        if (conPersona) {
            r.setUsuarioId(p.usuarioId());
        }
        r.setTipo(Reparto.TipoEnum.fromValue(p.tipo().name()));
        r.setMonto(MapeoDeBilletera.dinero(p.monto()));
        r.setEstado(Reparto.EstadoEnum.fromValue(p.estado()));
        p.espera().ifPresent(e -> r.setMotivoDeEspera(Reparto.MotivoDeEsperaEnum.fromValue(e.name())));
        r.setCreadoEn(p.creadoEn());
        p.pagadoEn().ifPresent(r::setPagadoEn);
        return r;
    }
}
