package bo.aportaya.garantia;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;

/** Doble declarado de la evidencia de {@code identidad}: el pacto de reclamos del step-up v2, sin firma RSA. */
final class EvidenciasDePrueba implements JwtDecoder {

    private final Map<String, Map<String, Object>> emitidas = new ConcurrentHashMap<>();

    static Map<String, Object> reclamos(UUID quien, UUID expediente, BigDecimal monto) {
        return new HashMap<>(Map.of(
                "iss",
                "aportaya-identidad",
                "aud",
                List.of("aportaya-garantia"),
                "sub",
                quien.toString(),
                "proposito",
                "ADMIN",
                "acr",
                "mfa",
                "acto",
                "CONFIRMAR_ANULACION_DE_EXPEDIENTE",
                "recurso",
                expediente.toString(),
                "monto",
                monto.setScale(2, RoundingMode.UNNECESSARY).toPlainString(),
                "moneda",
                "BOB",
                "exp",
                Instant.now().plusSeconds(60)));
    }

    String emitir(Map<String, Object> reclamos) {
        String token = UUID.randomUUID().toString();
        emitidas.put(token, reclamos);
        return token;
    }

    @Override
    public Jwt decode(String token) {
        var reclamos = emitidas.get(token);
        if (reclamos == null) {
            throw new BadJwtException("firma invalida");
        }
        return Jwt.withTokenValue(token)
                .header("alg", "none")
                .claims(c -> c.putAll(reclamos))
                .build();
    }
}
