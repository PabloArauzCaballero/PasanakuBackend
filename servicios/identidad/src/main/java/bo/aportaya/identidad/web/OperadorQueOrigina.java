package bo.aportaya.identidad.web;

import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.web.traza.TrazaDeLaPeticion;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.stereotype.Component;

/**
 * P-F6-2 (decision de Pablo, 2026-12-04: «registrar con el operador») · a nombre de QUIEN queda el rastro de una
 * lectura que kyc le pide a identidad ({@code POST /usuarios/titulares/consulta}).
 *
 * <p><b>Patron seguido.</b> El token del usuario reenviado ({@code ClienteDeServicio.propagarElToken}, comun-web):
 * kyc reenvia el token de acceso de quien esta en SU peticion (en el cotejo de titularidad, el de la persona que entregas
 * le reenvio). Como el {@code Authorization} ya lo ocupa la credencial
 * de servicio {@code SERVICIO_KYC} (que es la que autoriza la ruta), el token del operador viaja en una cabecera propia,
 * {@code Token-Del-Operador}, y se verifica igual que {@code Token-De-Alta} ({@code TokenDeAltaFirmado} de kyc) y la
 * evidencia step-up ({@code EvidenciaDeStepUpJwt}): con el {@link JwtDecoder} comun (firma contra el JWKS de identidad,
 * vigencia y lista de revocacion). Nada de una cabecera {@code X-User-Id} sin firmar (regla 98.6.2).
 *
 * <p>Vale solo si, denegando ante cualquier duda: pasa el decodificador, {@code exp} esta estrictamente en el futuro, es
 * un token de ACCESO (trae {@code rol} y no trae {@code proposito}, que llevan la evidencia step-up y el token de alta)
 * y {@code sub} es un UUID. Cualquier otra cosa es el mismo 403 ({@code AP-SEG-01}). Que el rol pueda dejar el rastro lo
 * decide el caso de uso. El token nunca va al log.
 */
@Component
public class OperadorQueOrigina {

    private static final Logger BITACORA = LoggerFactory.getLogger(OperadorQueOrigina.class);

    private final JwtDecoder decodificador;
    private final Clock reloj;

    @Autowired
    public OperadorQueOrigina(JwtDecoder decodificador) {
        this(decodificador, Clock.systemUTC());
    }

    OperadorQueOrigina(JwtDecoder decodificador, Clock reloj) {
        this.decodificador = decodificador;
        this.reloj = reloj;
    }

    /** El contexto del operador que firma {@code token}; 403 si no acredita a nadie. */
    public ContextoSesion de(String token) {
        if (token == null || token.isBlank()) {
            throw denegado("ausente");
        }
        Jwt jwt;
        try {
            jwt = decodificador.decode(token);
        } catch (JwtException invalido) {
            throw denegado(invalido.getClass().getSimpleName());
        }
        Instant ahora = reloj.instant();
        if (jwt.getExpiresAt() == null || !jwt.getExpiresAt().isAfter(ahora)) {
            throw denegado("vencido");
        }
        String rol = jwt.getClaimAsString("rol");
        if (rol == null || rol.isBlank() || jwt.hasClaim("proposito")) {
            throw denegado("no es un token de acceso");
        }
        UUID usuario;
        try {
            usuario = UUID.fromString(String.valueOf(jwt.getSubject()));
        } catch (IllegalArgumentException sujetoInvalido) {
            throw denegado("sujeto invalido");
        }
        return new ContextoSesion(
                usuario, rol, new Traza(TrazaDeLaPeticion.actual()), jwt.getClaimAsString("dispositivo"));
    }

    private static AccessDeniedException denegado(String motivo) {
        // Solo el motivo: el token es una credencial (regla 90.2.9).
        BITACORA.info("Token-Del-Operador rechazado: {}", motivo);
        return new AccessDeniedException("operador no acreditado");
    }
}
