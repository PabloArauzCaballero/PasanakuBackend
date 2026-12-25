package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.identidad.infraestructura.EmisorDeAcceso;
import bo.aportaya.identidad.infraestructura.EmisorParaKyc;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nimbusds.jose.crypto.RSASSAVerifier;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * H4.S3.M4 (AMB-F4) · la mitad PRODUCTORA del pacto {@code contratos/pactos/identidad-kyc-token-de-alta.json}: el token
 * que el alta CU-01 devuelve para completar el expediente, que ahora valida kyc con el JWKS de identidad. Los claims
 * esperados se leen del PACTO, no se copian: si alguien cambia el emisor o el pacto sin el otro, esta prueba se pone
 * roja. Emisor y JWKS son los de produccion ({@link EmisorDeAcceso} con una clave generada en memoria).
 *
 * <p>Tres niveles: correcto (los claims del pacto, firmados con la clave que publica el JWKS), limite (vence
 * exactamente al cabo de la vigencia pedida y no trae nada de una sesion) e invalido (un token alterado no verifica, el
 * de otra persona no es de este titular y la credencial de servicio no es un token de alta).
 */
class TokenDeAltaPactoContratoTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final UUID TITULAR = UUID.fromString("f4000000-0000-4000-8000-000000000001");
    private static final Duration VIGENCIA = Duration.ofMinutes(30);

    private static JsonNode pacto;
    private static EmisorDeAcceso emisor;
    private static EmisorParaKyc paraKyc;
    private static RSAKey publicada;

    @BeforeAll
    static void armar() throws Exception {
        pacto = JSON.readTree(Files.readString(
                raiz().resolve("contratos/pactos/identidad-kyc-token-de-alta.json"), StandardCharsets.UTF_8));
        emisor = new EmisorDeAcceso("", "");
        paraKyc = new EmisorParaKyc(emisor);
        publicada = (RSAKey) JWKSet.parse(emisor.jwks()).getKeys().get(0);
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

    private static SignedJWT verificado(String token) throws Exception {
        SignedJWT jwt = SignedJWT.parse(token);
        assertThat(jwt.verify(new RSASSAVerifier(publicada)))
                .as("firmado con la clave que identidad publica en su JWKS")
                .isTrue();
        return jwt;
    }

    @Test
    @DisplayName("correcto: el token del alta lleva exactamente los claims del pacto y verifica con el JWKS publicado")
    void losClaimsDelPacto() throws Exception {
        JWTClaimsSet claims =
                verificado(paraKyc.tokenDeAlta(TITULAR, VIGENCIA).token()).getJWTClaimsSet();

        assertThat(claims.getIssuer()).isEqualTo(pacto.at("/ejemplo/iss").asText());
        assertThat(claims.getAudience()).contains(pacto.at("/ejemplo/aud/0").asText());
        assertThat(claims.getSubject()).isEqualTo(TITULAR.toString());
        assertThat(claims.getStringClaim("proposito"))
                .isEqualTo(pacto.at("/ejemplo/proposito").asText());
        assertThat(UUID.fromString(claims.getJWTID())).isNotNull();
        for (JsonNode exigido : pacto.get("consumidorExige")) {
            assertThat(claims.getClaim(exigido.asText()))
                    .as("claim exigido por kyc: " + exigido.asText())
                    .isNotNull();
        }
    }

    @Test
    @DisplayName("limite: vence justo al cabo de la vigencia pedida y no trae rol, permisos ni sesion")
    void vigenciaCortaYSinSesion() throws Exception {
        EmisorDeAcceso.Emitido emitido = paraKyc.tokenDeAlta(TITULAR, VIGENCIA);
        JWTClaimsSet claims = verificado(emitido.token()).getJWTClaimsSet();

        Instant exp = claims.getExpirationTime().toInstant();
        Instant iat = claims.getIssueTime().toInstant();
        assertThat(Duration.between(iat, exp)).isEqualTo(VIGENCIA);
        assertThat(exp).isEqualTo(emitido.expiraEn().truncatedTo(ChronoUnit.SECONDS));
        for (JsonNode ausente : pacto.get("productorNoIncluye")) {
            assertThat(claims.getClaim(ausente.asText()))
                    .as("no es una sesion: sin " + ausente.asText())
                    .isNull();
        }
    }

    @Test
    @DisplayName("invalido: alterado no verifica, el de otra persona no es del titular y la credencial de servicio no"
            + " es un token de alta")
    void loQueNoEsUnTokenDeAlta() throws Exception {
        String token = paraKyc.tokenDeAlta(TITULAR, VIGENCIA).token();
        String[] partes = token.split("\\.");
        String otroSub = java.util.Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(new String(java.util.Base64.getUrlDecoder().decode(partes[1]), StandardCharsets.UTF_8)
                        .replace(TITULAR.toString(), UUID.randomUUID().toString())
                        .getBytes(StandardCharsets.UTF_8));
        assertThat(SignedJWT.parse(partes[0] + "." + otroSub + "." + partes[2]).verify(new RSASSAVerifier(publicada)))
                .isFalse();

        UUID otra = UUID.randomUUID();
        assertThat(verificado(paraKyc.tokenDeAlta(otra, VIGENCIA).token())
                        .getJWTClaimsSet()
                        .getSubject())
                .isNotEqualTo(TITULAR.toString());

        JWTClaimsSet servicio = verificado(paraKyc.deServicio(UUID.randomUUID(), Duration.ofMinutes(2))
                        .token())
                .getJWTClaimsSet();
        assertThat(servicio.getStringClaim("proposito")).isNull();
        assertThat(servicio.getAudience())
                .doesNotContain(pacto.at("/ejemplo/aud/0").asText());
    }
}
