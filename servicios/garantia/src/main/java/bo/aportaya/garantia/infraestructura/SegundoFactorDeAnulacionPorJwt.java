package bo.aportaya.garantia.infraestructura;

import bo.aportaya.garantia.dominio.puertos.SegundoFactorDeAnulacion;
import bo.aportaya.plataforma.dominio.Dinero;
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
 * La evidencia de step-up v2 atada a confirmar la anulacion de ESE expediente por ESE importe. No guarda cual se uso:
 * solo vale para su expediente, y un expediente se anula una sola vez.
 */
@Component
public class SegundoFactorDeAnulacionPorJwt implements SegundoFactorDeAnulacion {

    public static final String ACTO = "CONFIRMAR_ANULACION_DE_EXPEDIENTE";
    private static final Logger BITACORA = LoggerFactory.getLogger(SegundoFactorDeAnulacionPorJwt.class);

    private final JwtDecoder decodificador;
    private final String audiencia;

    public SegundoFactorDeAnulacionPorJwt(
            JwtDecoder decodificador, @Value("${aportaya.step-up.audiencia:aportaya-garantia}") String audiencia) {
        this.decodificador = decodificador;
        this.audiencia = audiencia;
    }

    @Override
    public boolean confirma(String evidencia, UUID usuarioId, UUID expedienteId, Dinero monto) {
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
                && expedienteId.toString().equals(jwt.getClaimAsString("recurso"))
                && monto.moneda().name().equals(jwt.getClaimAsString("moneda"))
                && importe != null
                && importe.matches("[0-9]{1,12}\\.[0-9]{2}")
                && new BigDecimal(importe).compareTo(monto.monto()) == 0;
    }
}
