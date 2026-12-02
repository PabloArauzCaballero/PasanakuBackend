package bo.aportaya.entregas.web;

import bo.aportaya.entregas.aplicacion.ConsultarEntregas;
import bo.aportaya.entregas.web.generado.modelo.Dinero;
import bo.aportaya.entregas.web.generado.modelo.EntregaEnLista;
import bo.aportaya.entregas.web.generado.modelo.EstadoDeEntrega;
import bo.aportaya.entregas.web.generado.modelo.FondeoDeLaEntrega;
import bo.aportaya.entregas.web.generado.modelo.LineaDeDeduccion;
import bo.aportaya.entregas.web.generado.modelo.OrdenVivaDeEntrega;
import bo.aportaya.entregas.web.generado.modelo.PaginaDeEntregas;
import bo.aportaya.entregas.web.generado.modelo.VistaDeEntrega;
import bo.aportaya.plataforma.dominio.Moneda;
import java.math.BigDecimal;
import java.math.RoundingMode;

/** El puente entre el {@code Dinero} del contrato y el del dominio. */
final class MapeoDeEntregas {

    private MapeoDeEntregas() {}

    static bo.aportaya.plataforma.dominio.Dinero dinero(Dinero valor) {
        return bo.aportaya.plataforma.dominio.Dinero.de(
                new BigDecimal(valor.getMonto()),
                Moneda.valueOf(valor.getMoneda().getValue()));
    }

    static Dinero dinero(bo.aportaya.plataforma.dominio.Dinero valor) {
        var salida = new Dinero();
        salida.setMonto(valor.monto().setScale(2, RoundingMode.UNNECESSARY).toPlainString());
        salida.setMoneda(Dinero.MonedaEnum.fromValue(valor.moneda().name()));
        return salida;
    }

    /** Un importe de la base con su moneda (columna al lado, regla 91.1.2); nulo si no hay. */
    static Dinero dinero(BigDecimal monto, String moneda) {
        return monto == null ? null : dinero(bo.aportaya.plataforma.dominio.Dinero.de(monto, Moneda.valueOf(moneda)));
    }

    static VistaDeEntrega vista(ConsultarEntregas.Vista v) {
        var d = v.detalle();
        var salida = new VistaDeEntrega();
        salida.setEntregaId(d.id());
        salida.setEstado(EstadoDeEntrega.fromValue(d.estado()));
        salida.setGrupoId(d.grupoId());
        salida.setPeriodoId(d.periodoId());
        salida.setTurnoId(d.turnoId());
        salida.setCupoId(d.cupoId());
        salida.setBeneficiarioId(d.beneficiarioId());
        salida.setFechaProgramada(d.fechaProgramada());
        salida.setMetodoDesembolso(d.metodoDesembolso());
        salida.setBruto(dinero(d.bruto(), d.moneda()));
        salida.setDeducciones(v.deducciones().stream()
                .map(x -> {
                    var linea = new LineaDeDeduccion();
                    linea.setTipo(x.tipo());
                    linea.setDescripcion(x.descripcion());
                    linea.setMonto(dinero(x.monto(), d.moneda()));
                    linea.setEsObligatoria(x.esObligatoria());
                    linea.setReferenciaOrigenId(x.referenciaOrigenId());
                    return linea;
                })
                .toList());
        salida.setTotalDeducciones(dinero(d.totalDeducciones(), d.moneda()));
        salida.setNeto(dinero(d.neto(), d.moneda()));
        salida.setMoneda(VistaDeEntrega.MonedaEnum.fromValue(d.moneda()));
        if (d.fondeoEstado() != null) {
            var f = new FondeoDeLaEntrega();
            f.setEstado(FondeoDeLaEntrega.EstadoEnum.fromValue(d.fondeoEstado()));
            f.setPozo(dinero(d.pozo(), d.moneda()));
            f.setConfirmado(dinero(d.confirmado(), d.moneda()));
            f.setCubiertoMutual(dinero(d.cubiertoMutual(), d.moneda()));
            f.setCubiertoEmpresa(dinero(d.cubiertoEmpresa(), d.moneda()));
            f.setPendiente(dinero(d.pendiente(), d.moneda()));
            f.setFondeadaPor(d.fondeadaPor());
            f.setFondeadaEn(d.fondeadaEn());
            salida.setFondeo(f);
        }
        salida.setAutorizadaPor(d.autorizadaPor());
        salida.setAutorizadaEn(d.autorizadaEn());
        salida.setEjecutadaPor(d.ejecutadaPor());
        if (d.ordenId() != null) {
            var o = new OrdenVivaDeEntrega();
            o.setOrdenId(d.ordenId());
            o.setEstado(d.ordenEstado());
            o.setMonto(dinero(d.ordenMonto(), d.moneda()));
            o.setCreadaEn(d.ordenCreadaEn());
            salida.setOrdenViva(o);
        }
        salida.setPuedoAutorizar(v.puedoAutorizar());
        salida.setPuedoEmitir(v.puedoEmitir());
        return salida;
    }

    static PaginaDeEntregas pagina(ConsultarEntregas.Pagina p) {
        var salida = new PaginaDeEntregas();
        salida.setItems(p.items().stream()
                .map(f -> {
                    var item = new EntregaEnLista();
                    item.setEntregaId(f.id());
                    item.setEstado(EstadoDeEntrega.fromValue(f.estado()));
                    item.setGrupoId(f.grupoId());
                    item.setPeriodoId(f.periodoId());
                    item.setTurnoId(f.turnoId());
                    item.setBeneficiarioId(f.beneficiarioId());
                    item.setBruto(dinero(f.bruto(), f.moneda()));
                    item.setNeto(dinero(f.neto(), f.moneda()));
                    item.setFechaProgramada(f.fechaProgramada());
                    item.setAutorizadaPor(f.autorizadaPor());
                    item.setTieneOrdenViva(f.conOrdenViva());
                    return item;
                })
                .toList());
        salida.setProximoFecha(p.proximoFecha().orElse(null));
        salida.setProximoId(p.proximoId().orElse(null));
        return salida;
    }
}
