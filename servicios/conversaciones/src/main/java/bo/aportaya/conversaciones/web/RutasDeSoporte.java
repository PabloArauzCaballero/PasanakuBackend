package bo.aportaya.conversaciones.web;

import bo.aportaya.conversaciones.aplicacion.chat.CU152Adjuntos.ArchivoSubido;
import bo.aportaya.conversaciones.aplicacion.soporte.AdjuntosDelTicket;
import bo.aportaya.conversaciones.aplicacion.soporte.CU160Conversar;
import bo.aportaya.conversaciones.aplicacion.soporte.CU160Conversar.Lado;
import bo.aportaya.conversaciones.aplicacion.soporte.CU160PedirAyuda;
import bo.aportaya.conversaciones.aplicacion.soporte.CU160PedirAyuda.Pedido;
import bo.aportaya.conversaciones.aplicacion.soporte.VistasDeSoporte.Referencia;
import bo.aportaya.conversaciones.aplicacion.tiempo_real.CU153EmitirBoleto;
import bo.aportaya.conversaciones.dominio.soporte.ErroresDeSoporte;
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
import bo.aportaya.conversaciones.web.generado.modelo.UrlTemporal;
import bo.aportaya.conversaciones.web.soporte.MapeoDeSoporte;
import bo.aportaya.conversaciones.web.tiempo_real.RutaDelSocket;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.traza.Traza;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.multipart.MultipartFile;

/**
 * CU-160 · lo que la persona hace con sus tickets. Todas exigen PARTICIPANTE y trabajan del lado PERSONA: el caso de uso
 * solo alcanza los suyos. Ninguna de estas rutas puede devolver una nota interna (ADR-075 §4).
 */
abstract class RutasDeSoporte extends RutasDeTiempoReal {

    private ObjectProvider<CU160PedirAyuda> pedir;
    private ObjectProvider<CU160Conversar> conversar;
    private ObjectProvider<AdjuntosDelTicket> adjuntosDeTicket;
    private ObjectProvider<CU153EmitirBoleto> boletos;

    @Autowired
    void conSoporte(
            ObjectProvider<CU160PedirAyuda> pedir,
            ObjectProvider<CU160Conversar> conversar,
            ObjectProvider<AdjuntosDelTicket> adjuntosDeTicket,
            ObjectProvider<CU153EmitirBoleto> boletos) {
        this.pedir = pedir;
        this.conversar = conversar;
        this.adjuntosDeTicket = adjuntosDeTicket;
        this.boletos = boletos;
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<AtencionDeSoporte> consultarAtencion() {
        Traza.marcarCasoDeUso("CU-160", "horario");
        return ResponseEntity.ok(MapeoDeSoporte.atencion(pedir.getObject().atencion()));
    }

    @Override
    @Permiso("PARTICIPANTE")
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
    public ResponseEntity<PaginaDeTickets> listarMisTickets(Integer limite, String cursor) {
        Traza.marcarCasoDeUso("CU-160", "mis-tickets");
        return ResponseEntity.ok(MapeoDeSoporte.tickets(pedir.getObject().listar(limite, cursor, sesion().actual())));
    }

    @Override
    @Permiso("PARTICIPANTE")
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
    public ResponseEntity<MensajeDeTicket> escribirEnMiTicket(UUID ticketId, EntradaMensajeDeTicket e) {
        Traza.marcarCasoDeUso("CU-160", ticketId.toString());
        return escribir(ticketId, Lado.PERSONA, e);
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<PaginaDeMensajesDeTicket> listarMensajesDeMiTicket(
            UUID ticketId, Long antesDeSecuencia, Long despuesDeSecuencia, Integer limite) {
        Traza.marcarCasoDeUso("CU-160", ticketId.toString());
        return mensajes(ticketId, Lado.PERSONA, antesDeSecuencia, despuesDeSecuencia, limite);
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<AdjuntoDeTicket> subirAdjuntoAMiTicket(UUID ticketId, MultipartFile archivo) {
        Traza.marcarCasoDeUso("CU-160", ticketId.toString());
        return subir(ticketId, Lado.PERSONA, archivo);
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<UrlTemporal> verAdjuntoDeMiTicket(UUID ticketId, UUID adjuntoId) {
        Traza.marcarCasoDeUso("CU-160", ticketId.toString());
        return verAdjunto(ticketId, adjuntoId, Lado.PERSONA);
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<Void> marcarLeidoMiTicket(UUID ticketId, EntradaLectura e) {
        Traza.marcarCasoDeUso("CU-160", ticketId.toString());
        return leer(ticketId, Lado.PERSONA, e);
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<BoletoDeTiempoReal> emitirBoletoDeSoporte() {
        Traza.marcarCasoDeUso("CU-160", "boleto");
        return boleto(AmbitoDeBoleto.SOPORTE_PERSONA);
    }

    // ---------------------------------------------------------------- comun a los dos lados

    final ResponseEntity<MensajeDeTicket> escribir(UUID ticketId, Lado lado, EntradaMensajeDeTicket e) {
        var v = conversar
                .getObject()
                .escribir(ticketId, lado, e.getIdCliente(), e.getTexto(), e.getAdjuntoId(), sesion().actual());
        return ResponseEntity.status(v.repetido() ? HttpStatus.OK : HttpStatus.CREATED)
                .body(MapeoDeSoporte.mensaje(v));
    }

    final ResponseEntity<PaginaDeMensajesDeTicket> mensajes(
            UUID ticketId, Lado lado, Long antes, Long despues, Integer limite) {
        return ResponseEntity.ok(MapeoDeSoporte.mensajes(conversar
                .getObject()
                .listar(ticketId, lado, antes, despues, limite, ipDeLaPeticion(), sesion().actual())));
    }

    final ResponseEntity<AdjuntoDeTicket> subir(UUID ticketId, Lado lado, MultipartFile archivo) {
        byte[] contenido;
        try {
            contenido = archivo.getBytes();
        } catch (java.io.IOException ilegible) {
            throw ErroresDeSoporte.adjuntoNoAdmitido("no se pudo leer el archivo");
        }
        var v = adjuntosDeTicket
                .getObject()
                .subir(ticketId, lado, new ArchivoSubido(archivo.getSize(), contenido), sesion().actual());
        return ResponseEntity.status(HttpStatus.CREATED).body(MapeoDeSoporte.adjunto(v));
    }

    final ResponseEntity<UrlTemporal> verAdjunto(UUID ticketId, UUID adjuntoId, Lado lado) {
        return ResponseEntity.ok(MapeoDeSoporte.url(
                adjuntosDeTicket.getObject().ver(ticketId, adjuntoId, lado, ipDeLaPeticion(), sesion().actual())));
    }

    final ResponseEntity<Void> leer(UUID ticketId, Lado lado, EntradaLectura e) {
        conversar.getObject().leer(ticketId, lado, e.getHastaSecuencia(), sesion().actual());
        return ResponseEntity.noContent().build();
    }

    final ResponseEntity<BoletoDeTiempoReal> boleto(AmbitoDeBoleto ambito) {
        var emitido = boletos.getObject().emitir(sesion().actual(), sesion().idDeLaSesion(), ambito);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(new BoletoDeTiempoReal(
                        emitido.boleto(),
                        emitido.venceEn(),
                        BoletoDeTiempoReal.RutaEnum.fromValue(RutaDelSocket.RUTA_PUBLICA),
                        BoletoDeTiempoReal.SubprotocoloEnum.fromValue(RutaDelSocket.SUBPROTOCOLO)));
    }
}
