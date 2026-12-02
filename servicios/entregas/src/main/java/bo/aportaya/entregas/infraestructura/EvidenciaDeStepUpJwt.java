package bo.aportaya.entregas.infraestructura;

import bo.aportaya.entregas.dominio.puertos.EvidenciaDeStepUp;
import java.math.BigDecimal;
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
 * La evidencia step-up de VERDAD, en todos los perfiles (mismo criterio que {@code EvidenciaDeStepUpJwt} de
 * identidad: el servidor TEST corre con el perfil {@code local}, y un doble que acepte cualquier cosa ahi es una
 * puerta abierta para autorizar o pagar una entrega).
 *
 * <p>Valida, en orden y denegando ante cualquier duda: firma y vigencia con el mismo JWKS del token de acceso,
 * {@code exp} sin margen, {@code iss = aportaya-identidad}, audiencia PROPIA de entregas ({@code aportaya-entregas}:
 * una evidencia para nucleo o identidad no sirve aca), {@code sub} = quien actua, {@code proposito = ADMIN} (acto de
 * operador de backoffice), {@code acr = mfa} y, contrato v2 (R10-03), {@code acto}, {@code recurso} (la entrega, la
 * orden o la cuenta) y {@code monto}/{@code moneda} (su neto) iguales a los del pedido; un acto sin plata (P-25) exige
 * que la evidencia NO traiga monto ni moneda. El {@code jti} lo consume quien actua, en su
 * transaccion ({@code EvidenciaStepUpRepositorio}).
 */
@Component
public class EvidenciaDeStepUpJwt implements EvidenciaDeStepUp {

    private static final Logger BITACORA = LoggerFactory.getLogger(EvidenciaDeStepUpJwt.class);
    private static final String ISS = "aportaya-identidad";
    private static final String PROPOSITO_ADMIN = "ADMIN";
    private static final String ACR_MFA = "mfa";

    private final JwtDecoder decodificador;
    private final String audiencia;

    public EvidenciaDeStepUpJwt(
            JwtDecoder decodificador,
            // R10-03: la audiencia de ESTE servicio. Antes era la de nucleo, y una sola evidencia servia en tres
            // servicios.
            @Value("${aportaya.step-up.audiencia:aportaya-entregas}") String audiencia) {
        this.decodificador = decodificador;
        this.audiencia = audiencia;
    }

    @Override
    public Optional<Valida> validar(UUID actorId, String evidencia, Atadura esperada) {
        if (evidencia == null || evidencia.isBlank()) {
            return Optional.empty();
        }
        Jwt jwt;
        try {
            jwt = decodificador.decode(evidencia);
        } catch (JwtException firmaOVigenciaInvalida) {
            // Nunca el JWT en el log: es evidencia de identidad. Solo el motivo.
            BITACORA.warn("Evidencia step-up de entregas rechazada: {}", firmaOVigenciaInvalida.getMessage());
            return Optional.empty();
        }
        // El decodificador comun tolera el desfase del token de ACCESO; la evidencia es prueba de un instante.
        Instant ahora = Instant.now();
        if (jwt.getExpiresAt() == null || !jwt.getExpiresAt().isAfter(ahora)) {
            return Optional.empty();
        }
        List<String> aud = jwt.getAudience();
        boolean valida = ISS.equals(jwt.getClaimAsString("iss"))
                && aud != null
                && aud.contains(audiencia)
                && actorId.toString().equals(jwt.getSubject())
                && PROPOSITO_ADMIN.equals(jwt.getClaimAsString("proposito"))
                && ACR_MFA.equals(jwt.getClaimAsString("acr"))
                && atada(jwt, esperada);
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

    /** R10-03 · el acto, el recurso y el monto que confirmo el segundo factor son exactamente los del pedido. */
    private static boolean atada(Jwt jwt, Atadura esperada) {
        if (esperada == null) {
            return false;
        }
        try {
            String monto = jwt.getClaimAsString("monto");
            boolean actoYRecurso = esperada.acto().equals(jwt.getClaimAsString("acto"))
                    && esperada.recurso().toString().equals(jwt.getClaimAsString("recurso"));
            if (esperada.monto() == null) {
                // P-25 · un acto sin plata (verificar una cuenta): la evidencia no trae monto ni moneda. Si los trae,
                // se firmo para otra cosa.
                return actoYRecurso && monto == null && jwt.getClaimAsString("moneda") == null;
            }
            return actoYRecurso
                    && monto != null
                    && new BigDecimal(monto).compareTo(esperada.monto()) == 0
                    && esperada.moneda().equals(jwt.getClaimAsString("moneda"));
        } catch (NumberFormatException montoIlegible) {
            return false;
        }
    }
}
