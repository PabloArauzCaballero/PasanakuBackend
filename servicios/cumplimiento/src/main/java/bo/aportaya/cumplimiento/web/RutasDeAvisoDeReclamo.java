package bo.aportaya.cumplimiento.web;

import bo.aportaya.cumplimiento.aplicacion.DestinatarioDelAvisoDeReclamo;
import bo.aportaya.cumplimiento.web.generado.ReclamosApi;
import bo.aportaya.cumplimiento.web.generado.modelo.DestinatarioDelAvisoDeReclamo200Response;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;

/**
 * CU-52 y CU-53 · la lectura entre servicios que necesita el aviso de un reclamo. Por setter y con {@link ObjectProvider}
 * para no sumar dependencias a las pruebas web que ya montan {@link ReclamosController}.
 */
abstract class RutasDeAvisoDeReclamo implements ReclamosApi {

    private SesionDeLaPeticion sesionDelAviso;
    private ObjectProvider<DestinatarioDelAvisoDeReclamo> destinatarios;

    @Autowired
    void conAvisoDeReclamo(SesionDeLaPeticion sesion, ObjectProvider<DestinatarioDelAvisoDeReclamo> destinatarios) {
        this.sesionDelAviso = sesion;
        this.destinatarios = destinatarios;
    }

    @Override
    @Permiso("SERVICIO_NOTIFICACIONES")
    public ResponseEntity<DestinatarioDelAvisoDeReclamo200Response> destinatarioDelAvisoDeReclamo(
            UUID agregadoId, String tipo) {
        // El generador no valida el enum de un parametro: lo que no es uno de los dos es entrada mal formada (400).
        if (!"RECLAMO".equals(tipo) && !"INSTANCIA".equals(tipo)) {
            throw new jakarta.validation.ConstraintViolationException("tipo desconocido", java.util.Set.of());
        }
        Traza.marcarCasoDeUso("CU-52", agregadoId.toString());
        return destinatarios
                .getObject()
                .de(agregadoId, "INSTANCIA".equals(tipo), sesionDelAviso.actual(), OrigenDeLaPeticion.ip())
                .map(d -> ResponseEntity.ok(new DestinatarioDelAvisoDeReclamo200Response()
                        .usuarioId(d.usuarioId())
                        .codigo(d.codigo())))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }
}
