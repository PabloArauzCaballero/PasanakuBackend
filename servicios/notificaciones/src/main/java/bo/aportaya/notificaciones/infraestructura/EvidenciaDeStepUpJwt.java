package bo.aportaya.notificaciones.infraestructura;

import bo.aportaya.notificaciones.dominio.puertos.EvidenciaDeStepUp;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.stereotype.Component;

/**
 * La evidencia de verdad en todos los perfiles (mismo criterio que {@code EvidenciaDeStepUpJwt} de entregas): firma y
 * vigencia con el JWKS de identidad, {@code exp} sin margen, emisor, audiencia PROPIA, sujeto, propósito, nivel, acto y
 * recurso. Un acto sin plata exige que la evidencia NO traiga monto: si lo trae, se firmó para otra cosa.
 */
@Component
public class EvidenciaDeStepUpJwt implements EvidenciaDeStepUp {

    private static final Logger BITACORA = LoggerFactory.getLogger(EvidenciaDeStepUpJwt.class);

    private final JwtDecoder decodificador;
    private final String audiencia;

    public EvidenciaDeStepUpJwt(
            JwtDecoder decodificador,
            @Value("${aportaya.step-up.audiencia:aportaya-notificaciones}") String audiencia) {
        this.decodificador = decodificador;
        this.audiencia = audiencia;
    }

    @Override
    public Optional<Valida> validar(UUID actorId, String evidencia, String acto, UUID recurso) {
        if (evidencia == null || evidencia.isBlank()) {
            return Optional.empty();
        }
        Jwt jwt;
        try {
            jwt = decodificador.decode(evidencia);
        } catch (JwtException firmaOVigenciaInvalida) {
            // Nunca el JWT en el log: es evidencia de identidad.
            BITACORA.warn(
                    "Evidencia step-up rechazada: {}",
                    firmaOVigenciaInvalida.getClass().getSimpleName());
            return Optional.empty();
        }
        if (jwt.getExpiresAt() == null || !jwt.getExpiresAt().isAfter(Instant.now())) {
            return Optional.empty();
        }
        List<String> aud = jwt.getAudience();
        boolean valida = "aportaya-identidad".equals(jwt.getClaimAsString("iss"))
                && aud != null
                && aud.contains(audiencia)
                && actorId.toString().equals(jwt.getSubject())
                && "ADMIN".equals(jwt.getClaimAsString("proposito"))
                && "mfa".equals(jwt.getClaimAsString("acr"))
                && acto.equals(jwt.getClaimAsString("acto"))
                && recurso.toString().equals(jwt.getClaimAsString("recurso"))
                && jwt.getClaimAsString("monto") == null
                && jwt.getClaimAsString("moneda") == null;
        if (!valida) {
            return Optional.empty();
        }
        try {
            return Optional.of(new Valida(
                    UUID.fromString(String.valueOf(jwt.getId())),
                    jwt.getExpiresAt().atOffset(ZoneOffset.UTC)));
        } catch (IllegalArgumentException jtiNoEsUuid) {
            return Optional.empty();
        }
    }
}
