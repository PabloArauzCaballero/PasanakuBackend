package bo.aportaya.identidad.infraestructura;

import bo.aportaya.identidad.dominio.AlcanceDeCuenta;
import bo.aportaya.identidad.dominio.puertos.CorreoDeCuenta;
import bo.aportaya.identidad.dominio.puertos.CorreoDeVerificacion;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** Adaptador sin salida para desarrollo; confirma el envio sin filtrar el codigo al log. */
@Component
@ConditionalOnProperty(name = "aportaya.correo.proveedor", havingValue = "local", matchIfMissing = true)
public class CorreoDeVerificacionLocal implements CorreoDeVerificacion, CorreoDeCuenta {

    private static final Logger BITACORA = LoggerFactory.getLogger(CorreoDeVerificacionLocal.class);

    @Override
    public void enviarCodigo(String destino, String codigo, Duration vigencia) {
        BITACORA.info("correo de verificacion preparado para un destino local ({} digitos)", codigo.length());
    }

    @Override
    public void enviarCodigoDeAcceso(String destino, String codigo, Duration vigencia) {
        BITACORA.info("correo de acceso preparado para un destino local ({} digitos)", codigo.length());
    }

    @Override
    public void enviarCodigoParaConfirmar(String destino, String codigo, Duration vigencia, String proposito) {
        BITACORA.info("correo para confirmar {} preparado ({} digitos)", proposito, codigo.length());
    }

    @Override
    public void enviarCodigoDeClaveOlvidada(String destino, String codigo, Duration vigencia) {
        BITACORA.info("correo de clave olvidada preparado para un destino local ({} digitos)", codigo.length());
    }

    @Override
    public void enviarCodigoDeRecuperacionAsistida(String destino, String codigo, Duration vigencia) {
        BITACORA.info("correo de recuperacion asistida preparado para un destino local ({} digitos)", codigo.length());
    }

    @Override
    public void avisarCorreoCambiado(String anterior) {
        BITACORA.info("aviso de correo cambiado preparado para un destino local");
    }

    @Override
    public void avisarCorreoReemplazado(String anterior) {
        BITACORA.info("aviso de correo reemplazado preparado para un destino local");
    }

    /** El enlace lleva el token: ni siquiera en desarrollo se escribe en el log. */
    @Override
    public void enviarInvitacion(String destino, String enlace, AlcanceDeCuenta alcance, Duration vigencia) {
        BITACORA.info("invitacion de cuenta preparada para un destino local (alcance={})", alcance);
    }

    /** El enlace lleva el token: ni siquiera en desarrollo se escribe en el log. */
    @Override
    public void enviarInvitacionDeSocio(String destino, String enlace, Duration vigencia) {
        BITACORA.info("invitacion de socio preparada para un destino local");
    }

    @Override
    public void enviarAvisoDeSocio(String destino, String urlDelPortal) {
        BITACORA.info("aviso de acceso de socio preparado para un destino local");
    }
}
