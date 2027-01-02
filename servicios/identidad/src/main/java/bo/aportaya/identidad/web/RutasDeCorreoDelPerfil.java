package bo.aportaya.identidad.web;

import bo.aportaya.identidad.aplicacion.ConsumirInvitacion;
import bo.aportaya.identidad.aplicacion.CorreoDelPerfil;
import bo.aportaya.identidad.aplicacion.InvitacionesDeCuenta;
import bo.aportaya.identidad.web.generado.modelo.ConfirmacionDeCorreoDelPerfil;
import bo.aportaya.identidad.web.generado.modelo.CorreoDelPerfilConfirmado;
import bo.aportaya.identidad.web.generado.modelo.SolicitudDeCorreoDelPerfil;
import bo.aportaya.identidad.web.generado.modelo.VerificacionCorreoSolicitada;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import jakarta.servlet.http.HttpServletRequest;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;

/** {@code /usuarios/yo/correo}: agregar o cambiar el correo propio (CU-09 §6). La cuenta sale siempre de la sesion. */
abstract class RutasDeCorreoDelPerfil extends RutasDeCelular {

    private final SesionDeLaPeticion sesionPropia;
    private final HttpServletRequest pedidoHttp;
    private CorreoDelPerfil correoDelPerfil;

    RutasDeCorreoDelPerfil(ConsumirInvitacion consumo, SesionDeLaPeticion sesion, HttpServletRequest peticion) {
        super(consumo, sesion, peticion);
        this.sesionPropia = sesion;
        this.pedidoHttp = peticion;
    }

    @Autowired(required = false) // los cortes web de otras rutas no lo arman; en el servicio esta siempre
    void conCorreoDelPerfil(CorreoDelPerfil correo) {
        this.correoDelPerfil = correo;
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<VerificacionCorreoSolicitada> pedirCodigoDeCorreoDelPerfil(
            UUID idempotencyKey, SolicitudDeCorreoDelPerfil cuerpo) {
        Traza.marcarCasoDeUso("CU-09", "correo-del-perfil");
        var salida = correoDelPerfil.pedirCodigo(
                cuerpo.getCorreo(),
                cuerpo.getClaveActual().toCharArray(),
                idempotencyKey,
                origen(),
                sesionPropia.actual());
        return ResponseEntity.accepted()
                .body(new VerificacionCorreoSolicitada(
                        salida.verificacionId(), salida.destinoEnmascarado(), salida.expiraEn()));
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<CorreoDelPerfilConfirmado> confirmarCorreoDelPerfil(ConfirmacionDeCorreoDelPerfil cuerpo) {
        Traza.marcarCasoDeUso("CU-09", "confirmar-correo-del-perfil");
        String enmascarado = correoDelPerfil.confirmar(
                cuerpo.getVerificacionId(), cuerpo.getCorreo(), cuerpo.getCodigo(), origen(), sesionPropia.actual());
        return ResponseEntity.ok(new CorreoDelPerfilConfirmado(enmascarado));
    }

    private InvitacionesDeCuenta.Origen origen() {
        String agente = pedidoHttp.getHeader("User-Agent");
        return new InvitacionesDeCuenta.Origen(
                String.valueOf(pedidoHttp.getRemoteAddr()),
                agente == null ? "desconocido" : agente,
                new bo.aportaya.plataforma.dominio.Traza(Traza.actual()));
    }
}
