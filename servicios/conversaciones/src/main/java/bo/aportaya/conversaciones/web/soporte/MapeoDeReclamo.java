package bo.aportaya.conversaciones.web.soporte;

import bo.aportaya.conversaciones.aplicacion.soporte.VistasDeSoporte;
import bo.aportaya.conversaciones.web.generado.modelo.PropuestaDeResolucion;
import bo.aportaya.conversaciones.web.generado.modelo.ReclamoDeEntrega;
import bo.aportaya.conversaciones.web.generado.modelo.ResolucionDeEntrega;

/** El reclamo de entrega (CU-162) al contrato. La propuesta solo existe del lado de quien atiende. */
final class MapeoDeReclamo {

    private MapeoDeReclamo() {}

    static ReclamoDeEntrega reclamo(VistasDeSoporte.VistaReclamo v) {
        if (v == null) {
            return null;
        }
        var r = new ReclamoDeEntrega();
        r.setReclamoId(v.id());
        r.setSocioId(v.socioId());
        r.setMotivo(v.motivo());
        r.setMonto(v.monto());
        r.setMoneda(v.moneda());
        r.setEstado(ReclamoDeEntrega.EstadoEnum.fromValue(v.estado()));
        r.setVenceRespuestaEn(v.venceRespuestaEn());
        r.setRespondidoEn(v.respondidoEn());
        r.setResolucion(v.resolucion() == null ? null : ResolucionDeEntrega.fromValue(v.resolucion()));
        r.setTerminadoEn(v.terminadoEn());
        return r;
    }

    static PropuestaDeResolucion propuesta(VistasDeSoporte.VistaPropuesta v) {
        if (v == null) {
            return null;
        }
        var p = new PropuestaDeResolucion();
        p.setResolucion(ResolucionDeEntrega.fromValue(v.resolucion()));
        p.setMotivo(v.motivo());
        p.setEsMia(v.esMia());
        p.setPropuestaEn(v.propuestaEn());
        return p;
    }
}
