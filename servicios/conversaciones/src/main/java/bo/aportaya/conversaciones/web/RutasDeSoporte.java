package bo.aportaya.conversaciones.web;

import bo.aportaya.conversaciones.aplicacion.soporte.AdjuntosDelTicket;
import bo.aportaya.conversaciones.aplicacion.soporte.CU160Conversar;
import bo.aportaya.conversaciones.aplicacion.soporte.CU160Conversar.Lado;
import bo.aportaya.conversaciones.aplicacion.soporte.CU160PedirAyuda;
import bo.aportaya.conversaciones.aplicacion.soporte.CU160PedirAyuda.Pedido;
import bo.aportaya.conversaciones.aplicacion.soporte.VistasDeSoporte.Referencia;
import bo.aportaya.conversaciones.aplicacion.tiempo_real.CU153EmitirBoleto;
import bo.aportaya.conversaciones.dominio.tiempo_real.AmbitoDeBoleto;
import bo.aportaya.conversaciones.web.generado.modelo.AdjuntoDeTicket;
import bo.aportaya.conversaciones.web.generado.modelo.AtencionDeSoporte;
import bo.aportaya.conversaciones.web.generado.modelo.BoletoDeTiempoReal;
import bo.aportaya.conversaciones.web.generado.modelo.EntradaLectura;
import bo.aportaya.conversaciones.web.generado.modelo.EntradaMensajeDeTicket;
import bo.aportaya.conversaciones.web.generado.modelo.EntradaTicket;
import bo.aportaya.conversaciones.web.generado.modelo.MensajeDeTicket;
import bo.aportaya.conversaciones.web.generado.modelo.PaginaDeMensajesDeTicket;
import bo.aportaya.conversaciones.web.generado.modelo.PaginaDeTickets;
import bo.aportaya.conversaciones.web.generado.modelo.Ticket;
import bo.aportaya.conversaciones.web.soporte.MapeoDeSoporte;
import bo.aportaya.conversaciones.web.soporte.RespuestasDelTicket;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.PermitidoEnRestriccion;
import bo.aportaya.plataforma.web.traza.Traza;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.multipart.MultipartFile;

/**
 * CU-160 · lo que la persona hace con sus tickets. Todas exigen PARTICIPANTE y trabajan del lado PERSONA: el caso de uso
 * solo alcanza los suyos. Ninguna de estas rutas puede devolver una nota interna (ADR-075 §4).
 */
abstract class RutasDeSoporte extends RutasDeTiempoReal {

    private ObjectProvider<CU160PedirAyuda> pedir;
    private RespuestasDelTicket hilo;

    /**
     * CU-134 (D-6): con la cuenta suspendida se piden, se leen y se contestan los casos propios. Subir fotos y cerrar el caso quedan
     * afuera. El boleto es de soporte y no sirve para el chat del marketplace.
     */
    private static final String SUSPENDIDA = "aportaya.conversaciones.cuenta-suspendida.pedir-soporte";

    @Autowired
    void conSoporte(
            ObjectProvider<CU160PedirAyuda> pedir,
            ObjectProvider<CU160Conversar> conversar,
            ObjectProvider<AdjuntosDelTicket> adjuntosDeTicket,
            ObjectProvider<CU153EmitirBoleto> boletos) {
        this.pedir = pedir;
        this.hilo = new RespuestasDelTicket(
                conversar, adjuntosDeTicket, boletos, this::sesion, RutasDeMensajes::ipDeLaPeticion);
    }

    @Override
    @Permiso("PARTICIPANTE")
    @PermitidoEnRestriccion(interruptor = SUSPENDIDA)
    public ResponseEntity<AtencionDeSoporte> consultarAtencion() {
        Traza.marcarCasoDeUso("CU-160", "horario");
        return ResponseEntity.ok(MapeoDeSoporte.atencion(pedir.getObject().atencion()));
    }

    @Override
    @Permiso("PARTICIPANTE")
    @PermitidoEnRestriccion(interruptor = SUSPENDIDA)
    public ResponseEntity<Ticket> abrirTicket(EntradaTicket e) {
        Traza.marcarCasoDeUso("CU-160", "abrir");
        var r = e.getReferencia();
        var v = pedir.getObject()
                .abrir(
                        new Pedido(
                                e.getIdCliente(),
                                e.getCategoria().getValue(),
                                e.getAsunto(),
                                e.getDescripcion(),
                                r == null ? null : new Referencia(r.getTipo().getValue(), r.getId())),
                        sesion().actual());
        return ResponseEntity.status(v.repetido() ? HttpStatus.OK : HttpStatus.CREATED)
                .body(MapeoDeSoporte.ticket(v));
    }

    @Override
    @Permiso("PARTICIPANTE")
    @PermitidoEnRestriccion(interruptor = SUSPENDIDA)
    public ResponseEntity<PaginaDeTickets> listarMisTickets(Integer limite, String cursor) {
        Traza.marcarCasoDeUso("CU-160", "mis-tickets");
        return ResponseEntity.ok(MapeoDeSoporte.tickets(pedir.getObject().listar(limite, cursor, sesion().actual())));
    }

    @Override
    @Permiso("PARTICIPANTE")
    @PermitidoEnRestriccion(interruptor = SUSPENDIDA)
    public ResponseEntity<Ticket> verMiTicket(UUID ticketId) {
        Traza.marcarCasoDeUso("CU-160", ticketId.toString());
        return ResponseEntity.ok(MapeoDeSoporte.ticket(pedir.getObject().ver(ticketId, sesion().actual())));
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<Ticket> cerrarMiTicket(UUID ticketId) {
        Traza.marcarCasoDeUso("CU-160", ticketId.toString());
        return ResponseEntity.ok(MapeoDeSoporte.ticket(pedir.getObject().cerrar(ticketId, sesion().actual())));
    }

    @Override
    @Permiso("PARTICIPANTE")
    @PermitidoEnRestriccion(interruptor = SUSPENDIDA)
    public ResponseEntity<MensajeDeTicket> escribirEnMiTicket(UUID ticketId, EntradaMensajeDeTicket e) {
        Traza.marcarCasoDeUso("CU-160", ticketId.toString());
        return hilo.escribir(ticketId, Lado.PERSONA, e);
    }

    @Override
    @Permiso("PARTICIPANTE")
    @PermitidoEnRestriccion(interruptor = SUSPENDIDA)
    public ResponseEntity<PaginaDeMensajesDeTicket> listarMensajesDeMiTicket(
            UUID ticketId, Long antesDeSecuencia, Long despuesDeSecuencia, Integer limite) {
        Traza.marcarCasoDeUso("CU-160", ticketId.toString());
        return hilo.mensajes(ticketId, Lado.PERSONA, antesDeSecuencia, despuesDeSecuencia, limite);
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<AdjuntoDeTicket> subirAdjuntoAMiTicket(UUID ticketId, MultipartFile archivo) {
        Traza.marcarCasoDeUso("CU-160", ticketId.toString());
        return hilo.subir(ticketId, Lado.PERSONA, archivo);
    }

    @Override
    @Permiso("PARTICIPANTE")
    @PermitidoEnRestriccion(interruptor = SUSPENDIDA)
    public ResponseEntity<Resource> verAdjuntoDeMiTicket(UUID ticketId, UUID adjuntoId) {
        Traza.marcarCasoDeUso("CU-160", ticketId.toString());
        return hilo.verAdjunto(ticketId, adjuntoId, Lado.PERSONA);
    }

    @Override
    @Permiso("PARTICIPANTE")
    @PermitidoEnRestriccion(interruptor = SUSPENDIDA)
    public ResponseEntity<Void> marcarLeidoMiTicket(UUID ticketId, EntradaLectura e) {
        Traza.marcarCasoDeUso("CU-160", ticketId.toString());
        return hilo.leer(ticketId, Lado.PERSONA, e);
    }

    @Override
    @Permiso("PARTICIPANTE")
    @PermitidoEnRestriccion(interruptor = SUSPENDIDA)
    public ResponseEntity<BoletoDeTiempoReal> emitirBoletoDeSoporte() {
        Traza.marcarCasoDeUso("CU-160", "boleto");
        return hilo.boleto(AmbitoDeBoleto.SOPORTE_PERSONA);
    }

    // ---------------------------------------------------------------- comun a los dos lados
}
