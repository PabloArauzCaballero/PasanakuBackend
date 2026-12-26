package bo.aportaya.nucleofinanciero.web;

import bo.aportaya.nucleofinanciero.aplicacion.SimulacionDeOperacion;
import bo.aportaya.nucleofinanciero.web.generado.modelo.SimulacionesDisponibles;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.PermisoAlternativo;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;

/** Que se puede simular en este ambiente: contesta 200 en todos, para que el menu del backoffice no lo averigue con un 404. */
abstract class RutasDeSimulaciones extends RutasDeRecargasSinAcreditar {

    private ObjectProvider<SimulacionDeOperacion> simulacion;

    @Autowired
    void conSimulaciones(ObjectProvider<SimulacionDeOperacion> simulacion) {
        this.simulacion = simulacion;
    }

    /** Tambien para quien puede simular una de las dos y no ve la bandeja de recargas. */
    @Override
    @Permiso("RECARGA_VER")
    @PermisoAlternativo({"RECARGA_ACREDITAR", "ENTREGA_EJECUTAR"})
    public ResponseEntity<SimulacionesDisponibles> verSimulaciones() {
        var s = simulacion.getObject();
        return ResponseEntity.ok(new SimulacionesDisponibles(s.simulaRecargas(), s.simulaRetiros()));
    }
}
