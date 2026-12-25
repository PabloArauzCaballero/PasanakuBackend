package bo.aportaya.kyc.aplicacion;

import bo.aportaya.kyc.dominio.BorradorOnboardingDatos;
import bo.aportaya.kyc.dominio.puertos.CorreoConfirmado;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * Guarda o actualiza el avance de los formularios del alta incompleto.
 *
 * <p>H4.S3.M4 (AMB-F5, opcion a): la ruta sigue sin sesion y con el mismo control compensatorio —solo escribe quien ya
 * demostro con el codigo que el correo es suyo—, pero el token de correo es de identidad: se le pregunta por su API
 * ({@link CorreoConfirmado}) ANTES de abrir la transaccion que escribe. El correo en blanco se rechaza antes de
 * preguntar (AP-CU01-07, como antes): no se le manda a identidad un pedido que no puede ser valido.
 */
@Service
public class GuardarBorradorOnboarding {

    private final CorreoConfirmado correos;
    private final BorradoresDelAlta borradores;

    public GuardarBorradorOnboarding(CorreoConfirmado correos, BorradoresDelAlta borradores) {
        this.correos = correos;
        this.borradores = borradores;
    }

    public BorradorOnboardingDatos ejecutar(UUID verificacionId, BorradorOnboardingDatos borrador, String trazaId) {
        if (borrador.correo() == null || borrador.correo().isBlank()) {
            throw new ErrorDeNegocio(CodigoError.de(1, 7), "El correo es obligatorio para el borrador.");
        }
        correos.comprobar(verificacionId, borrador.correo());
        return borradores.guardar(borrador, trazaId);
    }
}
