package bo.aportaya.grupos.web;

import bo.aportaya.grupos.aplicacion.ConsultarMisRetirosDeGrupos;
import bo.aportaya.grupos.web.generado.modelo.Dinero;
import bo.aportaya.grupos.web.generado.modelo.MiRetiroDeGrupo;
import bo.aportaya.grupos.web.generado.modelo.PaginaDeMisRetirosDeGrupos;

/** CU-65 · de los retiros propios al contrato. */
final class MapeoDeMisRetiros {

    private MapeoDeMisRetiros() {}

    static PaginaDeMisRetirosDeGrupos pagina(ConsultarMisRetirosDeGrupos.Pagina pagina) {
        var salida = new PaginaDeMisRetirosDeGrupos();
        salida.setItems(pagina.items().stream().map(MapeoDeMisRetiros::retiro).toList());
        pagina.proximo().ifPresent(salida::setProximo);
        return salida;
    }

    private static MiRetiroDeGrupo retiro(bo.aportaya.grupos.dominio.MiRetiroDeGrupo r) {
        var salida = new MiRetiroDeGrupo();
        salida.setSolicitudId(r.solicitudId());
        salida.setGrupoId(r.grupoId());
        salida.setGrupo(r.grupo());
        salida.setSolicitadoEn(r.solicitadoEn());
        salida.setEstado(MiRetiroDeGrupo.EstadoEnum.fromValue(r.estado().name()));
        r.estimado().ifPresent(d -> {
            var dinero = new Dinero();
            dinero.setMonto(
                    d.monto().setScale(2, java.math.RoundingMode.UNNECESSARY).toPlainString());
            dinero.setMoneda(Dinero.MonedaEnum.fromValue(d.moneda().name()));
            salida.setEstimado(dinero);
        });
        r.desde().ifPresent(salida::setDesde);
        return salida;
    }
}
