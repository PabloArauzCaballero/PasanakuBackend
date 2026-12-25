package bo.aportaya.garantia.web;

import bo.aportaya.garantia.aplicacion.ConsultarExpediente.Descargo;
import bo.aportaya.garantia.aplicacion.ConsultarExpediente.Vista;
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
                v.evidencias().stream()
                        .map(x -> new VistaDeEvidencia(
                                x.id(),
                                VistaDeEvidencia.TipoEnum.fromValue(x.tipo()),
                                x.descripcion(),
                                x.urlArchivo(),
                                x.hashArchivo(),
                                x.fechaHora()))
                        .toList());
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
