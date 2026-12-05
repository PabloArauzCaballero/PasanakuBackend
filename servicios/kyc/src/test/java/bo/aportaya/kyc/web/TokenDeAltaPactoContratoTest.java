package bo.aportaya.kyc.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Date;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

/**
 * H4.S3.M4 (AMB-F4) · la mitad CONSUMIDORA del pacto {@code contratos/pactos/identidad-kyc-token-de-alta.json}. El
 * validador es el de produccion ({@link TokenDeAltaFirmado}) con el decodificador que arma la plataforma (validadores
 * por defecto de Spring Security); los claims se leen del PACTO. Quien firma aca es una clave de prueba que hace de la
 * de identidad: la emision real la prueba {@code TokenDeAltaPactoContratoTest} de identidad.
 *
 * <p>Tres niveles: correcto (el ejemplo del pacto con su vencimiento vale), limite (una audiencia con otros servicios
 * ademas de kyc vale; vencer en este instante ya no) e invalido (cada caso de {@code consumidorRechaza}).
 */
class TokenDeAltaPactoContratoTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final Instant AHORA = Instant.now();

    private static JsonNode pacto;
    private static RSAKey clave;
    private static RSAKey forjada;
    private static TokenDeAltaFirmado validador;
    private static UUID titular;

    @BeforeAll
    static void armar() throws Exception {
        pacto = JSON.readTree(Files.readString(
                raiz().resolve("contratos/pactos/identidad-kyc-token-de-alta.json"), StandardCharsets.UTF_8));
        titular = UUID.fromString(pacto.at("/ejemplo/sub").asText());
        clave = new RSAKeyGenerator(2048).keyID("identidad-1").generate();
        forjada = new RSAKeyGenerator(2048).keyID("identidad-1").generate();
        var decodificador =
                NimbusJwtDecoder.withPublicKey(clave.toRSAPublicKey()).build();
        decodificador.setJwtValidator(JwtValidators.createDefault());
        validador = new TokenDeAltaFirmado(decodificador, Clock.fixed(AHORA, ZoneOffset.UTC));
    }

    private static Path raiz() {
        Path p = Path.of("").toAbsolutePath();
        while (p != null && !Files.isDirectory(p.resolve("contratos/pactos"))) {
            p = p.getParent();
        }
        if (p == null) {
            throw new IllegalStateException("No se encontro contratos/pactos");
        }
        return p;
    }

    /** El ejemplo del pacto, con iat y exp de una emision de 30 minutos, despues de aplicar el cambio. */
    private static String token(RSAKey firma, Consumer<JWTClaimsSet.Builder> cambio) throws Exception {
        JsonNode ej = pacto.get("ejemplo");
        var claims = new JWTClaimsSet.Builder()
                .issuer(ej.get("iss").asText())
                .audience(List.of(ej.at("/aud/0").asText()))
                .subject(ej.get("sub").asText())
                .jwtID(ej.get("jti").asText())
                .issueTime(Date.from(AHORA.minusSeconds(60)))
                .expirationTime(Date.from(AHORA.plusSeconds(1800)))
                .claim("proposito", ej.get("proposito").asText());
        cambio.accept(claims);
        var jwt = new SignedJWT(
                new JWSHeader.Builder(JWSAlgorithm.RS256)
                        .keyID(firma.getKeyID())
                        .build(),
                claims.build());
        jwt.sign(new RSASSASigner(firma));
        return jwt.serialize();
    }

    private static boolean vale(Consumer<JWTClaimsSet.Builder> cambio) throws Exception {
        return validador.valido(token(clave, cambio), titular);
    }

    @Test
    @DisplayName("correcto: el ejemplo del pacto, firmado por identidad y vigente, vale para su titular")
    void elEjemploDelPacto() throws Exception {
        assertThat(vale(c -> {})).isTrue();
    }

    @Test
    @DisplayName("limite: una audiencia con otros servicios ademas de kyc vale; vencer en este instante ya no vale")
    void bordes() throws Exception {
        assertThat(vale(c -> c.audience(
                        List.of("aportaya", pacto.at("/ejemplo/aud/0").asText()))))
                .isTrue();
        assertThat(vale(c -> c.expirationTime(Date.from(AHORA)))).isFalse();
    }

    @Test
    @DisplayName(
            "invalido: forjado, de otra persona, sin la audiencia de kyc, otro proposito, otro emisor, vencido o sin"
                    + " vencimiento no valen")
    void loQueElPactoRechaza() throws Exception {
        assertThat(pacto.get("consumidorRechaza")).hasSize(6);
        assertThat(validador.valido(token(forjada, c -> {}), titular)).isFalse();
        assertThat(validador.valido(token(clave, c -> {}), UUID.randomUUID())).isFalse();
        assertThat(vale(c -> c.audience(List.of("aportaya-entregas")))).isFalse();
        assertThat(vale(c -> c.claim("proposito", "ADMIN"))).isFalse();
        assertThat(vale(c -> c.issuer("otro-emisor"))).isFalse();
        assertThat(vale(c -> c.expirationTime(Date.from(AHORA.minusSeconds(120)))))
                .isFalse();
        assertThat(vale(c -> c.expirationTime(null))).isFalse();
    }
}
