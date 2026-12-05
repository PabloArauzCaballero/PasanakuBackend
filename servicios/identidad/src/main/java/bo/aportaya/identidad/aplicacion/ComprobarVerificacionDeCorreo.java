package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.infraestructura.VerificacionCorreoRepositorio;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * H4.S3.M4 (AMB-F5) · lo que {@code kyc} pregunta antes de guardar el borrador del alta, que ahora es suyo: que ese
 * codigo de correo ya se confirmo y es de ese correo. El token de verificacion es de identidad; kyc pregunta y no lee
 * la base ajena (98.1.1). Un id que no existe, un codigo sin confirmar y otro correo dan el mismo {@code AP-CU01-09}.
 */
@Service
public class ComprobarVerificacionDeCorreo {

    private final VerificacionCorreoRepositorio repositorio;

    public ComprobarVerificacionDeCorreo(VerificacionCorreoRepositorio repositorio) {
        this.repositorio = repositorio;
    }

    @Transactional(readOnly = true)
    public void ejecutar(UUID verificacionId, String correo, ContextoSesion ctx) {
        repositorio.comprobar(verificacionId, correo, ctx);
    }
}
