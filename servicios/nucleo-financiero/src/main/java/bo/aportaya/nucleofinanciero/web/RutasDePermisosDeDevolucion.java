package bo.aportaya.nucleofinanciero.web;

import bo.aportaya.nucleofinanciero.aplicacion.LiberarDevolucion;
import bo.aportaya.nucleofinanciero.web.generado.modelo.EntradaPermisoDeDevolucion;
import bo.aportaya.nucleofinanciero.web.generado.modelo.PermisoDeDevolucion;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

/** Condicion 84 (R-BIL-64): las dos firmas del permiso de una sola devolucion de un negocio frenado. Por setter. */
abstract class RutasDePermisosDeDevolucion extends RutasDeRestituciones {

    private ObjectProvider<LiberarDevolucion> liberar;
    private SesionDeLaPeticion sesionDelPermiso;

    @Autowired
    void conPermisos(ObjectProvider<LiberarDevolucion> liberar, SesionDeLaPeticion sesion) {
        this.liberar = liberar;
        this.sesionDelPermiso = sesion;
    }

    @Override
    @Permiso("CUMPLIMIENTO_CASOS_DECIDIR")
    public ResponseEntity<PermisoDeDevolucion> pedirPermisoDeDevolucion(
            UUID solicitudId, EntradaPermisoDeDevolucion cuerpo) {
        Traza.marcarCasoDeUso("CU-14", solicitudId.toString());
        var estado = liberar.getObject().pedir(solicitudId, cuerpo.getMotivo(), sesionDelPermiso.actual());
        return ResponseEntity.status(HttpStatus.CREATED).body(respuesta(estado));
    }

    @Override
    @Permiso("CUMPLIMIENTO_CASOS_DECIDIR")
    public ResponseEntity<PermisoDeDevolucion> aprobarPermisoDeDevolucion(UUID solicitudId) {
        Traza.marcarCasoDeUso("CU-14", solicitudId.toString());
        return ResponseEntity.ok(respuesta(liberar.getObject().aprobar(solicitudId, sesionDelPermiso.actual())));
    }

    private static PermisoDeDevolucion respuesta(LiberarDevolucion.Estado e) {
        return new PermisoDeDevolucion(
                e.solicitudId(), e.socioId(), PermisoDeDevolucion.EstadoEnum.fromValue(e.estado()));
    }
}
