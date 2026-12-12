package bo.aportaya.garantia.web;

import bo.aportaya.garantia.aplicacion.ApelacionDelDescargo;
import bo.aportaya.garantia.web.generado.modelo.SalidaApelacion;
import bo.aportaya.garantia.web.generado.modelo.SalidaResolucionApelacion;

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
}
