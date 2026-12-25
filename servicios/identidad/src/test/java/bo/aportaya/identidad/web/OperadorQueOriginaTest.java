package bo.aportaya.identidad.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

/**
 * P-F6-2 · el {@code Token-Del-Operador} que kyc reenvia a identidad, validado con un decodificador de verdad (firma RSA
 * real contra una clave publica, como el decodificador comun con el JWKS). Mismo molde que {@code TokenDeAltaFirmadoTest}
 * de kyc; las pruebas web doblan este validador.
 *
 * <p>Tres niveles: correcto (el token de acceso de un operador da SU contexto: usuario, rol y dispositivo); limite (vence
 * en este instante: ya no vale); invalido (forjado, mal formado, ausente, sin rol, con {@code proposito} —evidencia
 * step-up o token de alta—, sujeto que no es UUID, sin vencimiento): el mismo 403.
 */
class OperadorQueOriginaTest {

    private static final Instant AHORA = Instant.parse("2026-12-04T12:00:00Z");
    private static final UUID OPERADOR = UUID.fromString("f6000000-0000-4000-8000-000000000002");

    private static RSAKey clave;
    private static OperadorQueOrigina operador;

    @BeforeAll
    static void armar() throws Exception {
        clave = new RSAKeyGenerator(2048).keyID("identidad-1").generate();
        // Sin validadores de tiempo del decodificador: la vigencia la decide la pieza con su propio reloj.
        var decodificador =
                NimbusJwtDecoder.withPublicKey(clave.toRSAPublicKey()).build();
        decodificador.setJwtValidator(
                token -> org.springframework.security.oauth2.core.OAuth2TokenValidatorResult.success());
        operador = new OperadorQueOrigina(decodificador, Clock.fixed(AHORA, ZoneOffset.UTC));
    }

    private static String token(RSAKey firma, Consumer<JWTClaimsSet.Builder> cambio) throws Exception {
        // Los reclamos de un token de ACCESO de EmisorDeAcceso: sin iss ni proposito.
        var reclamos = new JWTClaimsSet.Builder()
                .subject(OPERADOR.toString())
                .jwtID(UUID.randomUUID().toString())
                .issueTime(Date.from(AHORA.minusSeconds(60)))
                .expirationTime(Date.from(AHORA.plusSeconds(900)))
                .claim("rol", "BACKOFFICE")
                .claim("permisos", List.of("VERIFICACION_RESOLVER"))
                .claim("dispositivo", "portal-de-riesgo");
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
    @DisplayName("correcto: el token de acceso del operador da su contexto (usuario, rol y dispositivo)")
    void contextoDelOperador() throws Exception {
        var ctx = operador.de(token(c -> {}));

        assertThat(ctx.usuarioId()).isEqualTo(OPERADOR);
        assertThat(ctx.rol()).isEqualTo("BACKOFFICE");
        assertThat(ctx.dispositivo()).isEqualTo("portal-de-riesgo");
    }

    @Test
    @DisplayName("limite: vencer en este instante ya no vale; un segundo despues de ahora todavia vale")
    void bordeDeVigencia() throws Exception {
        assertThatThrownBy(() -> operador.de(token(c -> c.expirationTime(Date.from(AHORA)))))
                .isInstanceOf(AccessDeniedException.class);
        assertThat(operador.de(token(c -> c.expirationTime(Date.from(AHORA.plusSeconds(1)))))
                        .usuarioId())
                .isEqualTo(OPERADOR);
    }

    @Test
    @DisplayName("invalido: sin rol, con proposito (step-up o alta), sujeto que no es UUID o sin vencimiento: 403")
    void noEsUnTokenDeAcceso() throws Exception {
        for (String t : List.of(
                token(c -> c.claim("rol", null)),
                token(c -> c.claim("rol", " ")),
                token(c -> c.claim("proposito", "ADMIN")),
                token(c -> c.claim("proposito", "alta-expediente")),
                token(c -> c.subject("no-es-uuid")),
                token(c -> c.expirationTime(null)))) {
            assertThatThrownBy(() -> operador.de(t)).isInstanceOf(AccessDeniedException.class);
        }
    }

    @Test
    @DisplayName("invalido: firmado con otra clave (forjado), mal formado, en blanco o ausente: 403")
    void forjadoOAusente() throws Exception {
        RSAKey otraClave = new RSAKeyGenerator(2048).keyID("forjada").generate();
        for (String t : new String[] {token(otraClave, c -> {}), "no.es.un-jwt", " ", null}) {
            assertThatThrownBy(() -> operador.de(t)).isInstanceOf(AccessDeniedException.class);
        }
    }
}
