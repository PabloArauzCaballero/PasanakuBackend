package bo.aportaya.conversaciones.infraestructura.soporte;

import bo.aportaya.conversaciones.dominio.soporte.SegundoFactorDeReclamo;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.stereotype.Component;

/**
 * La evidencia de step-up v2 atada a confirmar ESE reclamo por ESE importe. No guarda cual se uso: solo vale para su
 * reclamo, y un reclamo se resuelve una sola vez.
 */
@Component
public class SegundoFactorDeReclamoPorJwt implements SegundoFactorDeReclamo {

    public static final String ACTO = "CONFIRMAR_RECLAMO_DE_ENTREGA";
    private static final Logger BITACORA = LoggerFactory.getLogger(SegundoFactorDeReclamoPorJwt.class);

    private final JwtDecoder decodificador;
    private final String audiencia;

    public SegundoFactorDeReclamoPorJwt(
            JwtDecoder decodificador,
            @Value("${aportaya.step-up.audiencia:aportaya-conversaciones}") String audiencia) {
        this.decodificador = decodificador;
        this.audiencia = audiencia;
    }

    @Override
    public boolean confirma(String evidencia, UUID usuarioId, UUID reclamoId, BigDecimal monto, String moneda) {
        if (evidencia == null || evidencia.isBlank()) {
            return false;
        }
        Jwt jwt;
        try {
            jwt = decodificador.decode(evidencia);
        } catch (JwtException noVale) {
            // Nunca el JWT en el log: es evidencia de identidad (regla 90.2.1). Solo el motivo.
            BITACORA.warn("Segundo factor rechazado: {}", noVale.getMessage());
            return false;
        }
        String importe = jwt.getClaimAsString("monto");
        // El decodificador perdona el desfase del token de acceso; la evidencia vence exacta.
        return jwt.getExpiresAt() != null
                && jwt.getExpiresAt().isAfter(Instant.now())
                && "aportaya-identidad".equals(jwt.getClaimAsString("iss"))
                && jwt.getAudience() != null
                && jwt.getAudience().contains(audiencia)
                && usuarioId.toString().equals(jwt.getSubject())
                && "ADMIN".equals(jwt.getClaimAsString("proposito"))
                && "mfa".equals(jwt.getClaimAsString("acr"))
                && ACTO.equals(jwt.getClaimAsString("acto"))
                && reclamoId.toString().equals(jwt.getClaimAsString("recurso"))
                && moneda.equals(jwt.getClaimAsString("moneda"))
                && importe != null
                && importe.matches("[0-9]{1,12}\\.[0-9]{2}")
                && new BigDecimal(importe).compareTo(monto) == 0;
    }
}
