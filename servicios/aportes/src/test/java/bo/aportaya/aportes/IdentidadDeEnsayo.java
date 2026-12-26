package bo.aportaya.aportes;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;

/**
 * Doble declarado de {@code identidad} (regla 65): publica su clave y firma la evidencia de una cuota con la forma del contrato
 * (docs/auditoria-produccion/contratos/step-up-jwt.md, v5). Que identidad firma asi lo prueba {@code
 * CU04StepUpPorPropositoTest}, con el mismo pacto.
 */
final class IdentidadDeEnsayo {

    private final RSAKey clave;
    private final HttpServer servidor;

    IdentidadDeEnsayo() {
        try {
            clave = new RSAKeyGenerator(2048).keyID("k-ensayo").generate();
            byte[] publica = new JWKSet(clave.toPublicJWK()).toString().getBytes(StandardCharsets.UTF_8);
            servidor = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
            servidor.createContext("/jwks.json", x -> {
                x.getResponseHeaders().add("Content-Type", "application/json");
                x.sendResponseHeaders(200, publica.length);
                x.getResponseBody().write(publica);
                x.close();
            });
            servidor.start();
        } catch (JOSEException | IOException e) {
            throw new IllegalStateException(e);
        }
    }

    String jwks() {
        return "http://127.0.0.1:" + servidor.getAddress().getPort() + "/jwks.json";
    }

    /** Lo que se firma. Cada caso invalido cambia UN dato. */
    record Evidencia(UUID persona, String proposito, String audiencia, String acr, String ligadura, long venceEn) {
        static Evidencia de(UUID persona, String ligadura) {
            return new Evidencia(persona, "PAGO_CUOTA", "aportaya-aportes", "mfa", ligadura, 300);
        }
    }

    String firmar(Evidencia e) {
        return firmar(e, java.util.Map.of());
    }

    /** @param ademas lo que {@code identidad} agrega en algunos casos, tal cual va en el token */
    String firmar(Evidencia e, java.util.Map<String, Object> ademas) {
        var ahora = Instant.now();
        var datos = new JWTClaimsSet.Builder()
                .issuer("aportaya-identidad")
                .audience(e.audiencia())
                .subject(e.persona().toString())
                .jwtID(UUID.randomUUID().toString())
                .issueTime(Date.from(ahora.minusSeconds(10)))
                .expirationTime(Date.from(ahora.plusSeconds(e.venceEn())))
                .claim("proposito", e.proposito())
                .claim("acr", e.acr());
        if (e.ligadura() != null) {
            datos.claim("ligadura", e.ligadura());
        }
        ademas.forEach(datos::claim);
        try {
            var jwt = new SignedJWT(
                    new JWSHeader.Builder(JWSAlgorithm.RS256).keyID("k-ensayo").build(), datos.build());
            jwt.sign(new RSASSASigner(clave));
            return jwt.serialize();
        } catch (JOSEException noFirmo) {
            throw new IllegalStateException(noFirmo);
        }
    }
}
