package bo.aportaya.garantia.web;

import bo.aportaya.garantia.aplicacion.AnulacionDeExpedientes;
import bo.aportaya.garantia.web.generado.IncumplimientosApi;
import bo.aportaya.garantia.web.generado.modelo.EntradaConfirmacionDeAnulacion;
import bo.aportaya.garantia.web.generado.modelo.EntradaDecisionDeAnulacion;
import bo.aportaya.garantia.web.generado.modelo.EntradaPropuestaDeAnulacion;
import bo.aportaya.garantia.web.generado.modelo.EstadoDeAnulacion;
import bo.aportaya.garantia.web.generado.modelo.PaginaDeAnulacionesPendientes;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;

/**
 * Las rutas de {@code /incumplimientos/…/anulacion} (CU-25, dos personas). Base de {@link IncumplimientosController}: la
 * interfaz generada es una sola por prefijo. El proveedor es diferido para que las pruebas web de las demas rutas no
 * tengan que armar este caso de uso.
 */
abstract class AnulacionesController implements IncumplimientosApi {

    @Autowired
    private ObjectProvider<AnulacionDeExpedientes> anulaciones;

    @Autowired
    private SesionDeLaPeticion quien;

    @Override
    @Permiso("INCUMPLIMIENTO_RESOLVER")
    public ResponseEntity<PaginaDeAnulacionesPendientes> listarAnulacionesPendientes(Integer pagina, Integer limite) {
        Traza.marcarCasoDeUso("CU-25", "anulaciones-pendientes");
        var resultado = anulaciones.getObject().pendientes(pagina, limite, quien.actual(), OrigenDeLaPeticion.ip());
        return ResponseEntity.ok(MapeoDeAnulacion.pendientes(resultado, pagina, limite));
    }

    @Override
    @Permiso("INCUMPLIMIENTO_RESOLVER")
    public ResponseEntity<EstadoDeAnulacion> consultarAnulacion(UUID expedienteId) {
        Traza.marcarCasoDeUso("CU-25", expedienteId.toString());
        var estado = anulaciones.getObject().consultar(expedienteId, quien.actual(), OrigenDeLaPeticion.ip());
        return ResponseEntity.ok(MapeoDeAnulacion.estado(estado));
    }

    @Override
    @Permiso("INCUMPLIMIENTO_RESOLVER")
    public ResponseEntity<EstadoDeAnulacion> proponerAnulacion(UUID expedienteId, EntradaPropuestaDeAnulacion cuerpo) {
        Traza.marcarCasoDeUso("CU-25", expedienteId.toString());
        var estado = anulaciones.getObject().proponer(expedienteId, cuerpo.getMotivo(), quien.actual());
        return ResponseEntity.ok(MapeoDeAnulacion.estado(estado));
    }

    @Override
    @Permiso("INCUMPLIMIENTO_RESOLVER")
    public ResponseEntity<EstadoDeAnulacion> confirmarAnulacion(
            UUID expedienteId, EntradaConfirmacionDeAnulacion cuerpo) {
        Traza.marcarCasoDeUso("CU-25", expedienteId.toString());
        var estado = anulaciones
                .getObject()
                .confirmar(expedienteId, cuerpo.getPropuestaId(), cuerpo.getEvidenciaMfa(), quien.actual());
        return ResponseEntity.ok(MapeoDeAnulacion.estado(estado));
    }

    @Override
    @Permiso("INCUMPLIMIENTO_RESOLVER")
    public ResponseEntity<EstadoDeAnulacion> rechazarAnulacion(UUID expedienteId, EntradaDecisionDeAnulacion cuerpo) {
        Traza.marcarCasoDeUso("CU-25", expedienteId.toString());
        var estado = anulaciones.getObject().rechazar(expedienteId, cuerpo.getPropuestaId(), quien.actual());
        return ResponseEntity.ok(MapeoDeAnulacion.estado(estado));
    }
}
