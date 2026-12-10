package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.identidad.infraestructura.EmisorDeAcceso;
import bo.aportaya.identidad.infraestructura.EmisorParaKyc;
import bo.aportaya.identidad.infraestructura.ReclamosDeIdentidad;
import bo.aportaya.plataforma.web.seguridad.ValidadorDeEmisorYAudiencia;
import com.nimbusds.jwt.SignedJWT;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.ParseException;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;

/** F1.L4.M15 · lo que identidad emite lo acepta cada servicio con SU audiencia, y nadie mas. */
class EmisorDeAccesoAudienciaTest {

    private final EmisorDeAcceso emisor = new EmisorDeAcceso("", "");

    private static Jwt comoJwt(String compacto) throws ParseException {
        var c = SignedJWT.parse(compacto).getJWTClaimsSet();
        return Jwt.withTokenValue(compacto)
                .header("alg", "RS256")
                .issuer(c.getIssuer())
                .audience(c.getAudience())
                .subject(c.getSubject())
                .issuedAt(c.getIssueTime().toInstant())
                .expiresAt(c.getExpirationTime().toInstant())
                .build();
    }

    @Test
    @DisplayName("el token de acceso lleva iss y una aud por servicio, y cada servicio lo acepta con su audiencia")
    void cadaServicioAceptaSuAudiencia() throws ParseException {
        var emitido =
                emisor.emitir(UUID.randomUUID(), "PARTICIPANTE", List.of(), "SIMPLIFICADA", null, UUID.randomUUID());
        Jwt jwt = comoJwt(emitido.token());

        assertThat(jwt.getClaimAsString("iss")).isEqualTo("aportaya-identidad");
        for (String audiencia : ReclamosDeIdentidad.AUDIENCIAS_DE_ACCESO) {
            assertThat(new ValidadorDeEmisorYAudiencia("aportaya-identidad", audiencia)
                            .validate(jwt)
                            .hasErrors())
                    .as(audiencia)
                    .isFalse();
        }
        assertThat(new ValidadorDeEmisorYAudiencia("aportaya-identidad", "aportaya-comercios")
                        .validate(jwt)
                        .hasErrors())
                .isTrue();
    }

    @Test
    @DisplayName("deriva: la lista de audiencias de acceso es exactamente la de los servicios del repositorio")
    void laListaNoSeDesactualiza() throws IOException {
        Path p = Path.of("").toAbsolutePath();
        while (p != null && !Files.isDirectory(p.resolve("servicios"))) p = p.getParent();
        try (Stream<Path> dirs = Files.list(p.resolve("servicios"))) {
            List<String> reales = dirs.filter(Files::isDirectory)
                    .filter(d -> Files.exists(d.resolve("src/main/resources/application.yml")))
                    .map(d -> "aportaya-" + d.getFileName())
                    .sorted()
                    .toList();
            assertThat(ReclamosDeIdentidad.AUDIENCIAS_DE_ACCESO).containsExactlyInAnyOrderElementsOf(reales);
        }
    }

    @Test
    @DisplayName("pacto: el token emitido lleva todos los claims que el pacto declara y el iss que el pacto fija")
    void cumpleElPacto() throws IOException, ParseException {
        Path p = Path.of("").toAbsolutePath();
        while (p != null && !Files.isDirectory(p.resolve("contratos/pactos"))) p = p.getParent();
        var pacto = new com.fasterxml.jackson.databind.ObjectMapper()
                .readTree(Files.readString(p.resolve("contratos/pactos/identidad-servicios-token-de-acceso.json")));
        var emitido =
                emisor.emitir(UUID.randomUUID(), "PARTICIPANTE", List.of("X"), "SIMPLIFICADA", null, UUID.randomUUID());
        var claims = SignedJWT.parse(emitido.token()).getJWTClaimsSet().getClaims();

        pacto.get("claims").fieldNames().forEachRemaining(claim -> {
            if (!claim.equals("dispositivo"))
                assertThat(claims).as("claim %s del pacto", claim).containsKey(claim);
        });
        assertThat(claims.get("iss")).isEqualTo(pacto.at("/ejemplo/iss").asText());
        assertThat(pacto.at("/consumidorExige").toString()).contains("iss").contains("aud");
    }

    @Test
    @DisplayName("la credencial de servicio hacia kyc lleva iss y su propia aud, y un servicio ajeno la rechaza")
    void laCredencialDeServicioEsSoloParaKyc() throws ParseException {
        var emitido = new EmisorParaKyc(emisor).deServicio(UUID.randomUUID(), Duration.ofMinutes(5));
        Jwt jwt = comoJwt(emitido.token());

        // kyc configura las dos audiencias (aportaya.jwt.audiencia): su decodificador acepta la credencial de
        // servicio...
        assertThat(new ValidadorDeEmisorYAudiencia("aportaya-identidad", "aportaya-kyc,aportaya-kyc-servicio")
                        .validate(jwt)
                        .hasErrors())
                .isFalse();
        // ...pero NO es un token de alta: no lleva la audiencia de alta (pacto identidad-kyc-token-de-alta).
        assertThat(jwt.getAudience()).doesNotContain("aportaya-kyc");
        assertThat(new ValidadorDeEmisorYAudiencia("aportaya-identidad", "aportaya-kyc")
                        .validate(jwt)
                        .hasErrors())
                .isTrue();
        assertThat(new ValidadorDeEmisorYAudiencia("aportaya-identidad", "aportaya-nucleo-financiero")
                        .validate(jwt)
                        .hasErrors())
                .isTrue();
    }
}
