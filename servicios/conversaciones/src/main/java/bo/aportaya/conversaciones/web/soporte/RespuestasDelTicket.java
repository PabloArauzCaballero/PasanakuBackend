package bo.aportaya.conversaciones.web.soporte;

import bo.aportaya.conversaciones.aplicacion.chat.CU152Adjuntos.ArchivoSubido;
import bo.aportaya.conversaciones.aplicacion.soporte.AdjuntosDelTicket;
import bo.aportaya.conversaciones.aplicacion.soporte.CU160Conversar;
import bo.aportaya.conversaciones.aplicacion.soporte.CU160Conversar.Lado;
import bo.aportaya.conversaciones.aplicacion.tiempo_real.CU153EmitirBoleto;
import bo.aportaya.conversaciones.dominio.soporte.ErroresDeSoporte;
import bo.aportaya.conversaciones.dominio.tiempo_real.AmbitoDeBoleto;
import bo.aportaya.conversaciones.web.generado.modelo.AdjuntoDeTicket;
import bo.aportaya.conversaciones.web.generado.modelo.BoletoDeTiempoReal;
import bo.aportaya.conversaciones.web.generado.modelo.EntradaLectura;
import bo.aportaya.conversaciones.web.generado.modelo.EntradaMensajeDeTicket;
import bo.aportaya.conversaciones.web.generado.modelo.MensajeDeTicket;
import bo.aportaya.conversaciones.web.generado.modelo.PaginaDeMensajesDeTicket;
import bo.aportaya.conversaciones.web.tiempo_real.RutaDelSocket;
import bo.aportaya.plataforma.dominio.LecturaPorTramos;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.multipart.MultipartFile;

/**
 * Lo que las rutas de la persona (CU-160) y las del operador (CU-161) responden igual: el hilo, sus fotos, la lectura y
 * el boleto. Solo cambia el lado, que lo fija la ruta segun el permiso que exigio, nunca la peticion.
 */
public final class RespuestasDelTicket {

    private final ObjectProvider<CU160Conversar> conversar;
    private final ObjectProvider<AdjuntosDelTicket> adjuntos;
    private final ObjectProvider<CU153EmitirBoleto> boletos;
    private final Supplier<SesionDeLaPeticion> sesion;
    private final Supplier<String> ip;

    public RespuestasDelTicket(
            ObjectProvider<CU160Conversar> conversar,
            ObjectProvider<AdjuntosDelTicket> adjuntos,
            ObjectProvider<CU153EmitirBoleto> boletos,
            Supplier<SesionDeLaPeticion> sesion,
            Supplier<String> ip) {
        this.conversar = conversar;
        this.adjuntos = adjuntos;
        this.boletos = boletos;
        this.sesion = sesion;
        this.ip = ip;
    }

    public ResponseEntity<MensajeDeTicket> escribir(UUID ticketId, Lado lado, EntradaMensajeDeTicket e) {
        var v = conversar
                .getObject()
                .escribir(
                        ticketId,
                        lado,
                        e.getIdCliente(),
                        e.getTexto(),
                        e.getAdjuntoId(),
                        sesion.get().actual());
        return ResponseEntity.status(v.repetido() ? HttpStatus.OK : HttpStatus.CREATED)
                .body(MapeoDeSoporte.mensaje(v));
    }

    public ResponseEntity<PaginaDeMensajesDeTicket> mensajes(
            UUID ticketId, Lado lado, Long antes, Long despues, Integer limite) {
        return ResponseEntity.ok(MapeoDeSoporte.mensajes(conversar
                .getObject()
                .listar(
                        ticketId,
                        lado,
                        antes,
                        despues,
                        limite,
                        ip.get(),
                        sesion.get().actual())));
    }

    public ResponseEntity<AdjuntoDeTicket> subir(UUID ticketId, Lado lado, MultipartFile archivo) {
        var v = adjuntos.getObject()
                .subir(
                        ticketId,
                        lado,
                        new ArchivoSubido(archivo.getSize(), () -> bytes(archivo)),
                        sesion.get().actual());
        return ResponseEntity.status(HttpStatus.CREATED).body(MapeoDeSoporte.adjunto(v));
    }

    private static byte[] bytes(MultipartFile archivo) {
        try {
            return LecturaPorTramos.todo(archivo.getInputStream(), archivo.getSize());
        } catch (java.io.IOException ilegible) {
            throw ErroresDeSoporte.adjuntoNoAdmitido("no se pudo leer el archivo");
        }
    }

    public ResponseEntity<Resource> verAdjunto(UUID ticketId, UUID adjuntoId, Lado lado) {
        return MapeoDeSoporte.foto(adjuntos.getObject()
                .ver(ticketId, adjuntoId, lado, ip.get(), sesion.get().actual()));
    }

    public ResponseEntity<Void> leer(UUID ticketId, Lado lado, EntradaLectura e) {
        conversar
                .getObject()
                .leer(ticketId, lado, e.getHastaSecuencia(), sesion.get().actual());
        return ResponseEntity.noContent().build();
    }

    public ResponseEntity<BoletoDeTiempoReal> boleto(AmbitoDeBoleto ambito) {
        var emitido =
                boletos.getObject().emitir(sesion.get().actual(), sesion.get().idDeLaSesion(), ambito);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(new BoletoDeTiempoReal(
                        emitido.boleto(),
                        emitido.venceEn(),
                        BoletoDeTiempoReal.RutaEnum.fromValue(RutaDelSocket.RUTA_PUBLICA),
                        BoletoDeTiempoReal.SubprotocoloEnum.fromValue(RutaDelSocket.SUBPROTOCOLO)));
    }
}
