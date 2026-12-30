package bo.aportaya.nucleofinanciero.web;

import bo.aportaya.nucleofinanciero.aplicacion.ConsultarTitularesActivos;
import bo.aportaya.nucleofinanciero.web.generado.BilleteraApi;
import bo.aportaya.nucleofinanciero.web.generado.modelo.PaginaDeTitularesActivos;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;

/**
 * CU-34 · las personas con billetera activa, para que {@code notificaciones} les avise un precio nuevo, con la identidad
 * {@code SERVICIO_NOTIFICACIONES}. Por setter y con {@link ObjectProvider}, como {@link RutasDeOperacionesConfirmadas}.
 */
abstract class RutasDeTitularesActivos implements BilleteraApi {

    private SesionDeLaPeticion sesionDeTitulares;
    private ObjectProvider<ConsultarTitularesActivos> titulares;

    @Autowired
    void conTitularesActivos(SesionDeLaPeticion sesion, ObjectProvider<ConsultarTitularesActivos> titulares) {
        this.sesionDeTitulares = sesion;
        this.titulares = titulares;
    }

    @Override
    @Permiso("SERVICIO_NOTIFICACIONES")
    public ResponseEntity<PaginaDeTitularesActivos> listarTitularesConBilleteraActiva(UUID despuesDe, Integer limite) {
        Traza.marcarCasoDeUso("CU-34", "titulares");
        var pagina = titulares
                .getObject()
                .pagina(
                        Optional.ofNullable(despuesDe),
                        limite,
                        IdentidadDeServicio.como(sesionDeTitulares, ConsultarTitularesActivos.SERVICIO));
        var respuesta = new PaginaDeTitularesActivos();
        respuesta.setTitulares(pagina.titulares());
        pagina.siguiente().ifPresent(respuesta::setSiguiente);
        return ResponseEntity.ok(respuesta);
    }
}
