package bo.aportaya.nucleofinanciero.web;

import bo.aportaya.nucleofinanciero.aplicacion.LiberarDevolucion;
import bo.aportaya.nucleofinanciero.web.generado.modelo.DestinoDeDevolucion;
import bo.aportaya.nucleofinanciero.web.generado.modelo.DevolucionPorPermitir;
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

/** Condicion 84 (R-BIL-65): las dos firmas del permiso de una sola devolucion de un negocio frenado. Por setter. */
abstract class RutasDePermisosDeDevolucion extends RutasDeReclamos {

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

    @Override
    @Permiso("CUMPLIMIENTO_CASOS_DECIDIR")
    public ResponseEntity<DevolucionPorPermitir> consultarPermisoDeDevolucion(UUID solicitudId) {
        Traza.marcarCasoDeUso("CU-14", solicitudId.toString());
        var d = liberar.getObject().ver(solicitudId, OrigenDeLaPeticion.ip(), sesionDelPermiso.actual());
        var destinos = d.destinos().stream()
                .map(x -> new DestinoDeDevolucion(x.billeteraId(), x.tipo(), MapeoDeBilletera.dinero(x.monto())))
                .toList();
        return ResponseEntity.ok(new DevolucionPorPermitir(
                d.solicitudId(),
                d.socioId(),
                DevolucionPorPermitir.EstadoEnum.fromValue(d.estado()),
                MapeoDeBilletera.dinero(d.monto()),
                destinos));
    }

    private static PermisoDeDevolucion respuesta(LiberarDevolucion.Estado e) {
        return new PermisoDeDevolucion(
                e.solicitudId(), e.socioId(), PermisoDeDevolucion.EstadoEnum.fromValue(e.estado()));
    }
}
