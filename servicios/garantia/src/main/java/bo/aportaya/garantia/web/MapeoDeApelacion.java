package bo.aportaya.garantia.web;

import bo.aportaya.garantia.aplicacion.ApelacionDelDescargo;
import bo.aportaya.garantia.aplicacion.ConsultarExpediente.PaginaDeApelaciones;
import bo.aportaya.garantia.aplicacion.UnaApelacion;
import bo.aportaya.garantia.web.generado.modelo.PaginaDeApelacionesPendientes;
import bo.aportaya.garantia.web.generado.modelo.ResumenDeApelacionPendiente;
import bo.aportaya.garantia.web.generado.modelo.SalidaApelacion;
import bo.aportaya.garantia.web.generado.modelo.SalidaResolucionApelacion;
import bo.aportaya.garantia.web.generado.modelo.VistaDeApelacion;

/** H3.S6.M2 · de la salida del caso de uso a la del contrato. */
final class MapeoDeApelacion {

    private MapeoDeApelacion() {}

    static SalidaApelacion salida(ApelacionDelDescargo.SalidaApelacion s) {
        var r = new SalidaApelacion();
        r.setApelacionId(s.apelacionId());
        r.setEstado(s.estado());
        r.setEsNueva(s.esNueva());
        return r;
    }

    static SalidaResolucionApelacion salida(ApelacionDelDescargo.SalidaResolucionDeApelacion s) {
        var r = new SalidaResolucionApelacion();
        r.setApelacionId(s.apelacionId());
        r.setEstado(SalidaResolucionApelacion.EstadoEnum.fromValue(s.estado()));
        r.setEstadoDelExpediente(s.estadoDelExpediente());
        return r;
    }

    static PaginaDeApelacionesPendientes pendientes(PaginaDeApelaciones p, int pagina, int limite) {
        var items = p.items().stream()
                .map(a -> new ResumenDeApelacionPendiente(
                        a.expedienteId(),
                        a.codigoExpediente(),
                        a.tipo(),
                        a.severidad(),
                        MapeoDeGarantia.dinero(a.montoInvolucrado()),
                        a.presentadaEn(),
                        a.resolverAntesDe(),
                        a.impedimento()
                                .map(i -> ResumenDeApelacionPendiente.ImpedimentoEnum.fromValue(i.name()))
                                .orElse(null)))
                .toList();
        return new PaginaDeApelacionesPendientes(items, pagina, limite, p.total());
    }

    static VistaDeApelacion vista(UnaApelacion a) {
        return new VistaDeApelacion(
                VistaDeApelacion.EstadoEnum.fromValue(a.estado()),
                a.argumento(),
                a.presentadaEn(),
                a.resolverAntesDe(),
                a.resolucion(),
                a.resueltaEn(),
                a.impedimento()
                        .map(i -> VistaDeApelacion.ImpedimentoEnum.fromValue(i.name()))
                        .orElse(null));
    }
}
