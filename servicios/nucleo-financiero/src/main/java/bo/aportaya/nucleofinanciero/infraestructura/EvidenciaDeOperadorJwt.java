package bo.aportaya.nucleofinanciero.infraestructura;

import bo.aportaya.nucleofinanciero.dominio.puertos.EvidenciaDeOperador;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.stereotype.Component;

/**
 * La evidencia de operador de VERDAD, en TODOS los perfiles (R10-07: igual que entregas; un doble que acepta o
 * rechaza todo en el servidor TEST no ensaya nada). Valida firma y vigencia con el JWKS del token de acceso, {@code exp}
 * sin margen, {@code iss}, {@code aud = aportaya-nucleo-financiero}, {@code sub} = quien firma,
 * {@code proposito = ADMIN}, {@code acr = mfa} y, contrato v2 (R10-03), {@code acto}, {@code recurso} (la orden) y
 * {@code monto}/{@code moneda} iguales a los del pedido: la misma evidencia no sirve para otra orden, otro monto ni en
 * otro servicio (entregas exige su propia audiencia).
 */
@Component
public class EvidenciaDeOperadorJwt implements EvidenciaDeOperador {

    private static final Logger BITACORA = LoggerFactory.getLogger(EvidenciaDeOperadorJwt.class);
    private static final String ISS = "aportaya-identidad";
    private static final String AUD = "aportaya-nucleo-financiero";

    private final JwtDecoder decodificador;

    public EvidenciaDeOperadorJwt(JwtDecoder decodificador) {
        this.decodificador = decodificador;
    }

    @Override
    public Optional<Valida> validar(UUID actorId, String evidencia, Atadura esperada) {
        if (evidencia == null || evidencia.isBlank() || esperada == null) {
            return Optional.empty();
        }
        Jwt jwt;
        try {
            jwt = decodificador.decode(evidencia);
        } catch (JwtException firmaOVigenciaInvalida) {
            // Nunca el JWT en el log: es evidencia de identidad. Solo el motivo.
            BITACORA.warn("Evidencia step-up de operador rechazada: {}", firmaOVigenciaInvalida.getMessage());
            return Optional.empty();
        }
        if (jwt.getExpiresAt() == null || !jwt.getExpiresAt().isAfter(Instant.now())) {
            return Optional.empty();
        }
        List<String> aud = jwt.getAudience();
        String monto = jwt.getClaimAsString("monto");
        try {
            boolean valida = ISS.equals(jwt.getClaimAsString("iss"))
                    && aud != null
                    && aud.contains(AUD)
                    && actorId.toString().equals(jwt.getSubject())
                    && "ADMIN".equals(jwt.getClaimAsString("proposito"))
                    && "mfa".equals(jwt.getClaimAsString("acr"))
                    && esperada.acto().equals(jwt.getClaimAsString("acto"))
                    && esperada.recurso().toString().equals(jwt.getClaimAsString("recurso"))
                    && monto != null
                    && new BigDecimal(monto).compareTo(esperada.monto()) == 0
                    && esperada.moneda().equals(jwt.getClaimAsString("moneda"));
            return valida ? Optional.of(new Valida(UUID.fromString(String.valueOf(jwt.getId())))) : Optional.empty();
        } catch (IllegalArgumentException jtiOMontoIlegible) {
            return Optional.empty();
        }
    }
}
