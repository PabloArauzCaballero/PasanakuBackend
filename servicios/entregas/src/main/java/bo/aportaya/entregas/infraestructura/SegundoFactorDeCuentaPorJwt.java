package bo.aportaya.entregas.infraestructura;

import bo.aportaya.entregas.dominio.LigaduraDeCuenta;
import bo.aportaya.entregas.dominio.puertos.SegundoFactorDeCuenta;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.stereotype.Component;

/**
 * Verifica la evidencia con el mismo decodificador que el token de acceso, y despues lo propio del acto. La del operador es otra
 * ({@link EvidenciaDeStepUpJwt}): una no sirve en lugar de la otra, porque el proposito es distinto.
 *
 * <p>No guarda que evidencia ya se uso, y no hace falta: la de registrar nombra una cuenta que despues ya esta registrada, la
 * de pedir una revision nombra el rechazo que se revisa, y la de elegir principal nombra tambien la principal que habia.
 */
@Component
class SegundoFactorDeCuentaPorJwt implements SegundoFactorDeCuenta {

    private static final Logger BITACORA = LoggerFactory.getLogger(SegundoFactorDeCuentaPorJwt.class);

    private final JwtDecoder decodificador;
    private final String audiencia;

    SegundoFactorDeCuentaPorJwt(
            JwtDecoder decodificador, @Value("${aportaya.step-up.audiencia:aportaya-entregas}") String audiencia) {
        this.decodificador = decodificador;
        this.audiencia = audiencia;
    }

    @Override
    public boolean confirma(String evidencia, LigaduraDeCuenta acto) {
        Jwt jwt;
        try {
            jwt = decodificador.decode(evidencia);
        } catch (JwtException noVale) {
            // Nunca el JWT en el log: es evidencia de identidad (regla 90.2.1). Solo el motivo.
            BITACORA.warn("Confirmacion de cuenta destino rechazada: {}", noVale.getMessage());
            return false;
        }
        String ligada = jwt.getClaimAsString("ligadura");
        // El decodificador perdona 60 s de reloj; la evidencia vence exacta.
        return jwt.getExpiresAt() != null
                && jwt.getExpiresAt().isAfter(Instant.now())
                && "aportaya-identidad".equals(jwt.getClaimAsString("iss"))
                && jwt.getAudience() != null
                && jwt.getAudience().contains(audiencia)
                && acto.usuarioId().toString().equals(jwt.getSubject())
                && LigaduraDeCuenta.PROPOSITO.equals(jwt.getClaimAsString("proposito"))
                && "mfa".equals(jwt.getClaimAsString("acr"))
                && ligada != null
                && MessageDigest.isEqual(
                        ligada.getBytes(StandardCharsets.UTF_8), acto.huella().getBytes(StandardCharsets.UTF_8));
    }
}
