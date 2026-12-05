package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.infraestructura.BorradorOnboardingRepositorio.UsuarioIncompleto;
import bo.aportaya.identidad.infraestructura.VerificacionCorreoRepositorio;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * La transaccion de la confirmacion de correo: valida el OTP exacto, lo consume y lee la cuenta incompleta con ese
 * correo. Bean aparte de {@link ConfirmarVerificacionCorreo} (H4.S3.M4) para que la pregunta a kyc por el borrador
 * quede FUERA de esta transaccion: una llamada de red adentro la deja abierta esperando a otro servicio (invariante 6),
 * y {@code @Transactional} solo se aplica entre beans.
 *
 * <p>{@code noRollbackFor}: un codigo incorrecto suma un intento fallido que tiene que quedar escrito aunque la
 * operacion responda con el error.
 */
@Service
public class ConsumoDelCodigoDeCorreo {

    private final VerificacionCorreoRepositorio repositorio;
    private final Reloj reloj;

    public ConsumoDelCodigoDeCorreo(VerificacionCorreoRepositorio repositorio, Reloj reloj) {
        this.repositorio = repositorio;
        this.reloj = reloj;
    }

    @Transactional(noRollbackFor = ErrorDeNegocio.class)
    public Optional<UsuarioIncompleto> ejecutar(
            UUID id, String correo, String codigo, String ip, String agente, ContextoSesion ctx) {
        return repositorio.confirmar(
                id, correo, codigo, ip, agente, reloj.ahora().atOffset(ZoneOffset.UTC), ctx);
    }
}
