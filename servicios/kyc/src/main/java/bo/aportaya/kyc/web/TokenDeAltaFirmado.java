package bo.aportaya.kyc.web;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.stereotype.Component;

/**
 * H4.S3.M4 (AMB-F4) · el permiso de la persona que acaba de darse de alta para completar SU expediente KYC.
 *
 * <p>Las fotos se suben justo despues del alta, antes de que exista una sesion. El alta lo emite identidad, que es
 * quien crea la cuenta, y kyc lo valida: ya no es el HMAC con la pimienta compartida que identidad firmaba y validaba
 * sola ({@code TokenDeAlta}, que NO se copio), sino un JWT firmado con la clave de identidad y verificado contra su
 * JWKS con el decodificador comun, igual que entregas verifica la evidencia step-up ({@code EvidenciaDeStepUpJwt}).
 *
 * <p>Vale solo si, denegando ante cualquier duda: la firma y la vigencia pasan el decodificador, {@code exp} esta
 * ESTRICTAMENTE en el futuro (sin la tolerancia del token de acceso), {@code iss = aportaya-identidad}, la audiencia
 * contiene {@code aportaya-kyc} (un token para otro servicio no sirve aca), {@code sub} es ESE usuario y
 * {@code proposito = alta-expediente}. Un token ajeno, vencido, forjado, mal formado o ausente dan el mismo
 * {@code false}: no hay forma de usarlo para saber si un UUID es de alguien. El token nunca va al log.
 */
@Component
public class TokenDeAltaFirmado {

    static final String ISS = "aportaya-identidad";
    static final String AUDIENCIA = "aportaya-kyc";
    static final String PROPOSITO = "alta-expediente";

    private static final Logger BITACORA = LoggerFactory.getLogger(TokenDeAltaFirmado.class);

    private final JwtDecoder decodificador;
    private final Clock reloj;

    @Autowired
    public TokenDeAltaFirmado(JwtDecoder decodificador) {
        this(decodificador, Clock.systemUTC());
    }

    TokenDeAltaFirmado(JwtDecoder decodificador, Clock reloj) {
        this.decodificador = decodificador;
        this.reloj = reloj;
    }

    /** {@code true} solo si identidad lo firmo para ESE usuario, para ESTE proposito y no vencio. */
    public boolean valido(String token, UUID usuarioId) {
        if (token == null || token.isBlank() || usuarioId == null) {
            return false;
        }
        Jwt jwt;
        try {
            jwt = decodificador.decode(token);
        } catch (JwtException firmaOVigenciaInvalida) {
            // Solo el motivo: el token es una credencial y no se registra.
            BITACORA.info(
                    "token de alta rechazado: {}",
                    firmaOVigenciaInvalida.getClass().getSimpleName());
            return false;
        }
        Instant ahora = reloj.instant();
        if (jwt.getExpiresAt() == null || !jwt.getExpiresAt().isAfter(ahora)) {
            return false;
        }
        List<String> aud = jwt.getAudience();
        return ISS.equals(jwt.getClaimAsString("iss"))
                && aud != null
                && aud.contains(AUDIENCIA)
                && usuarioId.toString().equals(jwt.getSubject())
                && PROPOSITO.equals(jwt.getClaimAsString("proposito"));
    }
}
