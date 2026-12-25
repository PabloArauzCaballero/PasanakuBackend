package bo.aportaya.aportes.infraestructura;

import bo.aportaya.aportes.dominio.LigaduraDePago;
import bo.aportaya.aportes.dominio.SegundoFactorDePago;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.stereotype.Component;

/**
 * Verifica la evidencia con el MISMO decodificador que el token de acceso: firma, emisor y que este dirigida a {@code
 * aportaya-aportes}. Despues, lo propio del acto. Como {@code SegundoFactorStepUp} (nucleo-financiero).
 *
 * <p>No guarda que evidencia ya se uso, y no hace falta. La de una cuota nombra una obligacion y una clave, y esa pareja
 * identifica un solo pago: presentarla otra vez lo devuelve, tambien si despues se revirtio. La del pago automatico solo vale
 * si es posterior al ultimo cambio de la preferencia: apagarlo la deja sin efecto.
 */
@Component
class SegundoFactorDePagoPorJwt implements SegundoFactorDePago {

    private static final Logger BITACORA = LoggerFactory.getLogger(SegundoFactorDePagoPorJwt.class);

    private final JwtDecoder decodificador;

    SegundoFactorDePagoPorJwt(JwtDecoder decodificador) {
        this.decodificador = decodificador;
    }

    @Override
    public Optional<Instant> confirmadoEn(UUID usuarioId, String evidencia, LigaduraDePago acto) {
        Jwt jwt;
        try {
            jwt = decodificador.decode(evidencia);
        } catch (JwtException noVale) {
            // Nunca el JWT en el log: es evidencia de identidad (regla 90.2.1). Solo el motivo.
            BITACORA.warn("Confirmacion rechazada: {}", noVale.getMessage());
            return Optional.empty();
        }
        String ligada = jwt.getClaimAsString("ligadura");
        // El decodificador perdona 60 s de reloj; la evidencia vence exacta, como en nucleo-financiero.
        boolean vale = jwt.getExpiresAt() != null
                && jwt.getExpiresAt().isAfter(Instant.now())
                && usuarioId.toString().equals(jwt.getSubject())
                && acto.acto().name().equals(jwt.getClaimAsString("proposito"))
                && "mfa".equals(jwt.getClaimAsString("acr"))
                && ligada != null
                && MessageDigest.isEqual(
                        ligada.getBytes(StandardCharsets.UTF_8), acto.huella().getBytes(StandardCharsets.UTF_8));
        return vale ? Optional.ofNullable(jwt.getIssuedAt()) : Optional.empty();
    }
}
