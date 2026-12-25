package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.dominio.ResultadoConfirmacionCorreo;
import bo.aportaya.identidad.dominio.puertos.ExpedienteEnKyc;
import bo.aportaya.identidad.infraestructura.BorradorOnboardingRepositorio;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Valida el OTP exacto y lo consume para que pueda respaldar una sola alta; devuelve el borrador del alta incompleta.
 *
 * <p><b>H4.S3.M4 (AMB-F5, opcion a).</b> El borrador vive en {@code kyc}. Mientras conviven las dos versiones de la app,
 * esta confirmacion lo SIGUE devolviendo: primero se consume el codigo ({@link ConsumoDelCodigoDeCorreo}, su propia
 * transaccion) y despues, ya fuera de ella, se le pide a kyc el borrador y el documento de la cuenta incompleta.
 *
 * <p><b>Degradacion declarada (98.2.4).</b> Si kyc no responde, el codigo ya quedo confirmado y la respuesta no se
 * cae: con cuenta incompleta se devuelven sus datos de identidad sin el documento (la app pide el documento); sin
 * cuenta, «no hay alta a medias». Lo que se pierde en ese caso es el borrador guardado en kyc, que la persona vuelve a
 * cargar. Nunca se inventa un dato.
 */
@Service
public class ConfirmarVerificacionCorreo {

    private static final Logger BITACORA = LoggerFactory.getLogger(ConfirmarVerificacionCorreo.class);

    private final ConsumoDelCodigoDeCorreo consumo;
    private final ExpedienteEnKyc kyc;

    public ConfirmarVerificacionCorreo(ConsumoDelCodigoDeCorreo consumo, ExpedienteEnKyc kyc) {
        this.consumo = consumo;
        this.kyc = kyc;
    }

    public ResultadoConfirmacionCorreo ejecutar(
            UUID id, String correo, String codigo, String ip, String agente, ContextoSesion ctx) {
        var confirmacion = consumo.ejecutar(id, correo, codigo, ip, agente, ctx);
        if (confirmacion.reintento()) {
            // F1.L4.M12: reenviar el codigo correcto no vuelve a entregar el borrador (PII).
            return new ResultadoConfirmacionCorreo(true, false, null);
        }
        var incompleto = confirmacion.incompleto();
        ExpedienteEnKyc.BorradorDelAlta deKyc;
        try {
            deKyc = kyc.borradorDelAlta(
                    correo,
                    incompleto
                            .map(BorradorOnboardingRepositorio.UsuarioIncompleto::id)
                            .orElse(null));
        } catch (ErrorDeNegocio kycNoRespondio) {
            // Ni el correo ni el codigo en el log: solo que se degrado.
            BITACORA.warn("confirmacion de correo sin borrador de kyc: {}", kycNoRespondio.codigo());
            deKyc = ExpedienteEnKyc.BorradorDelAlta.vacio();
        }
        if (deKyc.borrador().isPresent()) {
            return new ResultadoConfirmacionCorreo(true, true, deKyc.borrador().get());
        }
        if (incompleto.isPresent()) {
            return new ResultadoConfirmacionCorreo(
                    true,
                    true,
                    BorradorOnboardingRepositorio.deUsuarioIncompleto(
                            incompleto.get(), correo, deKyc.documento().orElse(null)));
        }
        return new ResultadoConfirmacionCorreo(true, false, null);
    }
}
