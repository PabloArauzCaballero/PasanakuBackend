package bo.aportaya.garantia.web;

import bo.aportaya.garantia.aplicacion.ConsultarExpediente.Descargo;
import bo.aportaya.garantia.aplicacion.ConsultarExpediente.Pagina;
import bo.aportaya.garantia.aplicacion.ConsultarExpediente.PaginaSinAviso;
import bo.aportaya.garantia.aplicacion.ConsultarExpediente.Vista;
import bo.aportaya.garantia.web.generado.modelo.ExpedienteSinAviso;
import bo.aportaya.garantia.web.generado.modelo.PaginaDeDescargosPendientes;
import bo.aportaya.garantia.web.generado.modelo.PaginaDeExpedientesSinAviso;
import bo.aportaya.garantia.web.generado.modelo.ResumenDeDescargoPendiente;
import bo.aportaya.garantia.web.generado.modelo.VistaDeDescargo;
import bo.aportaya.garantia.web.generado.modelo.VistaDeEvidencia;
import bo.aportaya.garantia.web.generado.modelo.VistaDeExpediente;

/** El expediente que lee Cumplimiento, a la forma del contrato. */
final class MapeoDeExpediente {

    private MapeoDeExpediente() {}

    static VistaDeExpediente vista(Vista v) {
        return new VistaDeExpediente(
                        v.expedienteId(),
                        v.codigoExpediente(),
                        v.tipo(),
                        v.severidad(),
                        v.estado(),
                        MapeoDeGarantia.dinero(v.montoInvolucrado()),
                        v.diasMoraAlDetectar(),
                        v.numeroReincidencia(),
                        v.notificadoEn(),
                        v.fechaLimiteSubsanacion(),
                        v.descargo().map(MapeoDeExpediente::descargo).orElse(null),
                        v.apelacion().map(MapeoDeApelacion::vista).orElse(null),
                        v.evidencias().stream()
                                .map(x -> new VistaDeEvidencia(
                                        x.id(),
                                        VistaDeEvidencia.TipoEnum.fromValue(x.tipo()),
                                        x.descripcion(),
                                        x.urlArchivo(),
                                        x.hashArchivo(),
                                        x.fechaHora()))
                                .toList())
                .reemplazaA(v.reemplazaA().orElse(null));
    }

    static PaginaDeDescargosPendientes pendientes(Pagina p, int pagina, int limite) {
        var items = p.items().stream()
                .map(d -> new ResumenDeDescargoPendiente(
                        d.expedienteId(),
                        d.codigoExpediente(),
                        d.tipo(),
                        d.severidad(),
                        ResumenDeDescargoPendiente.EstadoDelDescargoEnum.fromValue(d.estadoDelDescargo()),
                        MapeoDeGarantia.dinero(d.montoInvolucrado()),
                        d.presentadoEn()))
                .toList();
        return new PaginaDeDescargosPendientes(items, pagina, limite, p.total());
    }

    static PaginaDeExpedientesSinAviso sinAviso(PaginaSinAviso p, int pagina, int limite) {
        var items = p.items().stream()
                .map(x -> new ExpedienteSinAviso(
                        x.expedienteId(),
                        x.codigoExpediente(),
                        ExpedienteSinAviso.AvisoQueFaltaEnum.fromValue(x.avisoQueFalta()),
                        x.desde(),
                        x.vencia(),
                        x.restringida(),
                        x.frenadoDesde().orElse(null),
                        x.frenadoPor()
                                .map(ExpedienteSinAviso.FrenadoPorEnum::fromValue)
                                .orElse(null),
                        x.vecesFrenado()))
                .toList();
        return new PaginaDeExpedientesSinAviso(items, pagina, limite, p.total());
    }

    static VistaDeDescargo descargo(Descargo d) {
        return new VistaDeDescargo(
                d.id(),
                VistaDeDescargo.EstadoEnum.fromValue(d.estado()),
                d.argumento(),
                d.evidenciasJson(),
                d.presentadoEn(),
                d.resolucion(),
                d.resueltoEn());
    }
}
