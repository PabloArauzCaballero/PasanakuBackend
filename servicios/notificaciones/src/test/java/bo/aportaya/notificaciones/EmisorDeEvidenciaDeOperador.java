package bo.aportaya.notificaciones;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import java.time.Instant;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

/**
 * DOBLE DECLARADO de {@code identidad} (regla 65): firma evidencias step-up v2 con RS256. Lo que se prueba ({@code
 * EvidenciaDeStepUpJwt}) es la validación de producción; lo único simulado es quién firma.
 */
final class EmisorDeEvidenciaDeOperador {

    private final RSAKey clave;
    private final RSAKey ajena;

    EmisorDeEvidenciaDeOperador() {
        try {
            clave = new RSAKeyGenerator(2048).keyID("prueba").generate();
            ajena = new RSAKeyGenerator(2048).keyID("prueba").generate();
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
    }

    JwtDecoder decodificador() {
        try {
            return NimbusJwtDecoder.withPublicKey(clave.toRSAPublicKey()).build();
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
    }

    String correcta(UUID operador, UUID recurso) {
        return con(operador, recurso, Map.of());
    }

    /** La correcta, con los claims de {@code cambios} pisados. */
    String con(UUID operador, UUID recurso, Map<String, Object> cambios) {
        return firmar(operador, recurso, cambios, 300, clave);
    }

    String vencida(UUID operador, UUID recurso) {
        return firmar(operador, recurso, Map.of(), -1, clave);
    }

    String deOtraClave(UUID operador, UUID recurso) {
        return firmar(operador, recurso, Map.of(), 300, ajena);
    }

    private static String firmar(UUID operador, UUID recurso, Map<String, Object> cambios, int vida, RSAKey con) {
        Map<String, Object> claims = new HashMap<>(Map.of(
                "iss", "aportaya-identidad",
                "aud", "aportaya-notificaciones",
                "sub", operador.toString(),
                "jti", UUID.randomUUID().toString(),
                "proposito", "ADMIN",
                "acr", "mfa",
                "acto", "CAMBIAR_PROVEEDOR_DE_MENSAJERIA",
                "recurso", recurso.toString()));
        claims.putAll(cambios);
        var b = new JWTClaimsSet.Builder()
                .issueTime(Date.from(Instant.now().minusSeconds(5)))
                .expirationTime(Date.from(Instant.now().plusSeconds(vida)));
        claims.forEach(b::claim);
        try {
            var jwt = new SignedJWT(
                    new JWSHeader.Builder(JWSAlgorithm.RS256)
                            .keyID(con.getKeyID())
                            .build(),
                    b.build());
            jwt.sign(new RSASSASigner(con));
            return jwt.serialize();
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
    }
}
