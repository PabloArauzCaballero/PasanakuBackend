package bo.aportaya.grupos.web;

import bo.aportaya.grupos.aplicacion.ConsultarMisRetirosDeGrupos;
import bo.aportaya.grupos.aplicacion.VerAntesDeRetirarse;
import bo.aportaya.grupos.dominio.PosicionAlRetirarse;
import bo.aportaya.grupos.web.generado.modelo.Dinero;
import bo.aportaya.grupos.web.generado.modelo.MiRetiroDeGrupo;
import bo.aportaya.grupos.web.generado.modelo.PaginaDeMisRetirosDeGrupos;
import bo.aportaya.grupos.web.generado.modelo.PreviaDeRetiro;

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
        r.estimado().map(MapeoDeMisRetiros::dinero).ifPresent(salida::setEstimado);
        r.desde().ifPresent(salida::setDesde);
        return salida;
    }

    static PreviaDeRetiro previa(VerAntesDeRetirarse.Previa p) {
        var salida = new PreviaDeRetiro();
        salida.setPosicion(
                PreviaDeRetiro.PosicionEnum.fromValue(p.posicion().tipo().name()));
        salida.setMomento(
                p.posicion().momentoDeLiquidacion() == PosicionAlRetirarse.Momento.AL_CIERRE_DEL_CICLO
                        ? PreviaDeRetiro.MomentoEnum.AL_CIERRE
                        : PreviaDeRetiro.MomentoEnum.AL_INSTANTE);
        if (p.posicion().tipo() == PosicionAlRetirarse.Tipo.ACREEDORA
                && !p.posicion().monto().esCero()) {
            salida.setMontoADevolver(dinero(p.posicion().monto()));
        }
        p.desde().ifPresent(salida::setDesde);
        return salida;
    }

    private static Dinero dinero(bo.aportaya.plataforma.dominio.Dinero d) {
        var dinero = new Dinero();
        dinero.setMonto(
                d.monto().setScale(2, java.math.RoundingMode.UNNECESSARY).toPlainString());
        dinero.setMoneda(Dinero.MonedaEnum.fromValue(d.moneda().name()));
        return dinero;
    }
}
