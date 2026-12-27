package bo.aportaya.conversaciones.web;

import bo.aportaya.conversaciones.aplicacion.soporte.CU160CalificarAtencion;
import bo.aportaya.conversaciones.aplicacion.soporte.CU161RespuestasGuardadas;
import bo.aportaya.conversaciones.aplicacion.soporte.CU161RespuestasGuardadas.Borrador;
import bo.aportaya.conversaciones.web.generado.modelo.EntradaEncuesta;
import bo.aportaya.conversaciones.web.generado.modelo.EntradaRespuesta;
import bo.aportaya.conversaciones.web.generado.modelo.ListaDeRespuestas;
import bo.aportaya.conversaciones.web.generado.modelo.PaginaDeVersiones;
import bo.aportaya.conversaciones.web.generado.modelo.RespuestaGuardada;
import bo.aportaya.conversaciones.web.generado.modelo.Ticket;
import bo.aportaya.conversaciones.web.soporte.MapeoDeSoporte;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.traza.Traza;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;

/** CU-160 · la encuesta de la persona, y CU-161 · las respuestas guardadas del equipo. */
abstract class RutasDeRespuestas extends RutasDeAtencion {

    private ObjectProvider<CU160CalificarAtencion> calificar;
    private ObjectProvider<CU161RespuestasGuardadas> guardadas;

    @Autowired
    void conRespuestas(
            ObjectProvider<CU160CalificarAtencion> calificar, ObjectProvider<CU161RespuestasGuardadas> guardadas) {
        this.calificar = calificar;
        this.guardadas = guardadas;
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<Ticket> calificarMiTicket(UUID ticketId, EntradaEncuesta e) {
        Traza.marcarCasoDeUso("CU-160", ticketId.toString());
        return ResponseEntity.ok(MapeoDeSoporte.ticket(
                calificar.getObject().calificar(ticketId, e.getPuntaje(), e.getComentario(), sesion().actual())));
    }

    @Override
    @Permiso("TICKET_ATENDER")
    public ResponseEntity<ListaDeRespuestas> listarRespuestasGuardadas() {
        Traza.marcarCasoDeUso("CU-161", "respuestas");
        return ResponseEntity.ok(MapeoDeSoporte.respuestas(guardadas.getObject().listar(sesion().actual())));
    }

    @Override
    @Permiso("RESPUESTA_SOPORTE_EDITAR")
    public ResponseEntity<RespuestaGuardada> guardarRespuesta(UUID respuestaId, EntradaRespuesta e) {
        Traza.marcarCasoDeUso("CU-161", respuestaId.toString());
        var borrador = new Borrador(
                e.getTitulo(),
                e.getTexto(),
                e.getCategoria() == null ? null : e.getCategoria().getValue(),
                e.getVersion());
        return ResponseEntity.ok(
                MapeoDeSoporte.respuesta(guardadas.getObject().guardar(respuestaId, borrador, sesion().actual())));
    }

    @Override
    @Permiso("RESPUESTA_SOPORTE_EDITAR")
    public ResponseEntity<Void> archivarRespuesta(UUID respuestaId) {
        Traza.marcarCasoDeUso("CU-161", respuestaId.toString());
        guardadas.getObject().archivar(respuestaId, sesion().actual());
        return ResponseEntity.noContent().build();
    }

    @Override
    @Permiso("RESPUESTA_SOPORTE_EDITAR")
    public ResponseEntity<PaginaDeVersiones> listarVersionesDeRespuesta(
            UUID respuestaId, Integer limite, Long antesDeVersion) {
        Traza.marcarCasoDeUso("CU-161", respuestaId.toString());
        return ResponseEntity.ok(MapeoDeSoporte.versiones(
                guardadas.getObject().versiones(respuestaId, antesDeVersion, limite, sesion().actual())));
    }
}
