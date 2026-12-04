package bo.aportaya.kyc.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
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
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

/**
 * H4.S3.M4 (AMB-F4) · el token de alta que firma identidad, validado por kyc con un decodificador de verdad: firma RSA
 * real contra una clave publica, como hace el decodificador comun con el JWKS. Reemplaza, para el token, a las
 * pruebas de vencido y forjado que identidad hacia con su HMAC; las pruebas web doblan este validador.
 *
 * <p>Tres niveles: correcto (el token de ESE usuario); limite (vence en el instante exacto: ya no vale, sin tolerancia;
 * la audiencia trae tambien otras); invalido (otro usuario, otra audiencia, otro proposito, otro emisor, sin
 * vencimiento, firmado con otra clave, mal formado, ausente).
 */
class TokenDeAltaFirmadoTest {

    private static final Instant AHORA = Instant.parse("2026-12-04T12:00:00Z");
    private static final UUID TITULAR = UUID.fromString("f3000000-0000-4000-8000-000000000001");

    private static RSAKey clave;
    private static TokenDeAltaFirmado validador;

    @BeforeAll
    static void armar() throws Exception {
        clave = new RSAKeyGenerator(2048).keyID("identidad-1").generate();
        // Sin validadores de tiempo del decodificador: la vigencia la decide el validador con su propio reloj.
        var decodificador =
                NimbusJwtDecoder.withPublicKey(clave.toRSAPublicKey()).build();
        decodificador.setJwtValidator(
                token -> org.springframework.security.oauth2.core.OAuth2TokenValidatorResult.success());
        validador = new TokenDeAltaFirmado(decodificador, Clock.fixed(AHORA, ZoneOffset.UTC));
    }

    private static String token(RSAKey firma, Consumer<JWTClaimsSet.Builder> cambio) throws Exception {
        var reclamos = new JWTClaimsSet.Builder()
                .issuer("aportaya-identidad")
                .audience(List.of("aportaya-kyc"))
                .subject(TITULAR.toString())
                .jwtID(UUID.randomUUID().toString())
                .issueTime(Date.from(AHORA.minusSeconds(60)))
                .expirationTime(Date.from(AHORA.plusSeconds(1800)))
                .claim("proposito", "alta-expediente");
        cambio.accept(reclamos);
        var jwt = new SignedJWT(
                new JWSHeader.Builder(JWSAlgorithm.RS256)
                        .keyID(firma.getKeyID())
                        .build(),
                reclamos.build());
        jwt.sign(new RSASSASigner(firma));
        return jwt.serialize();
    }

    private static String token(Consumer<JWTClaimsSet.Builder> cambio) throws Exception {
        return token(clave, cambio);
    }

    @Test
    @DisplayName("correcto: el token que identidad firmo para ESE usuario y ESTE proposito vale")
    void tokenDelTitular() throws Exception {
        assertThat(validador.valido(token(c -> {}), TITULAR)).isTrue();
    }

    @Test
    @DisplayName("limite: una audiencia con otros servicios ademas de kyc vale; vencer en este instante ya no vale")
    void bordes() throws Exception {
        assertThat(validador.valido(token(c -> c.audience(List.of("aportaya", "aportaya-kyc"))), TITULAR))
                .isTrue();
        assertThat(validador.valido(token(c -> c.expirationTime(Date.from(AHORA))), TITULAR))
                .isFalse();
    }

    @Test
    @DisplayName("invalido: otro usuario, otra audiencia, otro proposito, otro emisor o sin vencimiento no valen")
    void reclamosAjenos() throws Exception {
        assertThat(validador.valido(token(c -> {}), UUID.randomUUID())).isFalse();
        assertThat(validador.valido(token(c -> c.audience(List.of("aportaya-entregas"))), TITULAR))
                .isFalse();
        assertThat(validador.valido(token(c -> c.claim("proposito", "ADMIN")), TITULAR))
                .isFalse();
        assertThat(validador.valido(token(c -> c.issuer("otro-emisor")), TITULAR))
                .isFalse();
        assertThat(validador.valido(token(c -> c.expirationTime(null)), TITULAR))
                .isFalse();
        assertThat(validador.valido(token(c -> c.expirationTime(Date.from(AHORA.minusSeconds(1)))), TITULAR))
                .isFalse();
    }

    @Test
    @DisplayName("invalido: firmado con otra clave (forjado), mal formado, en blanco o ausente no valen")
    void forjadoOMalFormado() throws Exception {
        // La clave del falsificador se genera aca y no en armar(): dos claves RSA de 2048 bits en el mismo
        // @BeforeAll se comian casi todo el limite de 5s del corredor con la maquina cargada.
        RSAKey otraClave = new RSAKeyGenerator(2048).keyID("forjada").generate();
        assertThat(validador.valido(token(otraClave, c -> {}), TITULAR)).isFalse();
        assertThat(validador.valido("no.es.un-jwt", TITULAR)).isFalse();
        assertThat(validador.valido("1767225600.abcdef", TITULAR)).isFalse();
        assertThat(validador.valido(" ", TITULAR)).isFalse();
        assertThat(validador.valido(null, TITULAR)).isFalse();
        assertThat(validador.valido(token(c -> {}), null)).isFalse();
    }
}
