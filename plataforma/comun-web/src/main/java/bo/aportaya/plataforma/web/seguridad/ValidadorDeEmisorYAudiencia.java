package bo.aportaya.plataforma.web.seguridad;

import java.util.List;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;

/**
 * F1.L4.M15 (IDCU-SEG-005): un token firmado por identidad solo vale en el servicio al que va dirigido.
 *
 * <p>La firma prueba QUIEN emitio; no prueba PARA QUIEN. Sin {@code iss}/{@code aud} validados, el token que identidad
 * firmo para un servicio (la evidencia de step-up de entregas, la credencial de alta de kyc) se acepta tambien en los
 * otros trece: es el mismo JWKS. Aca se exigen las dos cosas:
 *
 * <ul>
 *   <li>{@code iss} igual al emisor configurado ({@code aportaya.jwt.emisor});
 *   <li>{@code aud} contiene alguna audiencia de ESTE servicio ({@code aportaya.jwt.audiencia}, por omision
 *       {@code aportaya-<spring.application.name>}). Un {@code aud} ausente, vacio o ajeno se rechaza: sale 401.
 * </ul>
 */
public class ValidadorDeEmisorYAudiencia implements OAuth2TokenValidator<Jwt> {

    private static final OAuth2Error EMISOR_AJENO =
            new OAuth2Error("invalid_token", "El token no lo emitio identidad", null);

    private static final OAuth2Error AUDIENCIA_AJENA =
            new OAuth2Error("invalid_token", "El token no esta dirigido a este servicio", null);

    private final String emisor;
    private final List<String> audiencias;

    /** {@code audiencia}: una o varias separadas por coma (kyc acepta la suya y la de la credencial de servicio). */
    public ValidadorDeEmisorYAudiencia(String emisor, String audiencia) {
        if (emisor == null || emisor.isBlank() || audiencia == null || audiencia.isBlank()) {
            throw new IllegalStateException("aportaya.jwt.emisor y aportaya.jwt.audiencia son obligatorias: un servicio"
                    + " que no sabe para quien es un token acepta el de cualquiera (F1.L4.M15).");
        }
        this.emisor = emisor;
        this.audiencias = java.util.Arrays.stream(audiencia.split(","))
                .map(String::trim)
                .filter(a -> !a.isEmpty())
                .toList();
    }

    @Override
    public OAuth2TokenValidatorResult validate(Jwt token) {
        String iss = token.getClaimAsString("iss");
        if (!emisor.equals(iss)) {
            return OAuth2TokenValidatorResult.failure(EMISOR_AJENO);
        }
        List<String> aud = token.getAudience();
        if (aud == null || aud.stream().noneMatch(audiencias::contains)) {
            return OAuth2TokenValidatorResult.failure(AUDIENCIA_AJENA);
        }
        return OAuth2TokenValidatorResult.success();
    }
}
