package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.identidad.infraestructura.EmisorDeAcceso;
import bo.aportaya.identidad.infraestructura.EmisorParaKyc;
import bo.aportaya.identidad.web.OperadorQueOrigina;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.yaml.snakeyaml.Yaml;

/**
 * P-F6-2 · la consulta de titulares del lado de identidad (productor), contra el pacto
 * {@code contratos/pactos/kyc-identidad-titulares.json}. Lo que kyc pone en {@code Token-Del-Operador} es un token de
 * ACCESO que firma este servicio: aca se emite con el {@link EmisorDeAcceso} REAL y lo valida {@link OperadorQueOrigina}
 * con un decodificador armado con la clave que el emisor publica en su JWKS. Y el pacto contra el {@code identidad.yaml}
 * REAL. El rastro con el rol real de la base lo prueba {@code CUConsultarTitularesConRolRealTest}.
 *
 * <p>Tres niveles: correcto (el token de acceso de un operador acredita a ESE operador con SU rol); limite (los roles
 * privilegiados del pacto son los que la politica admite: cada uno queda acreditado); invalido (el token de alta, la
 * evidencia step-up y un token firmado por otro emisor no acreditan a nadie: 403).
 */
class TitularesParaKycPactoContratoTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String PACTO = "contratos/pactos/kyc-identidad-titulares.json";

    private static JsonNode pacto;
    private static EmisorDeAcceso emisor;
    private static OperadorQueOrigina operador;

    @BeforeAll
    static void armar() throws Exception {
        pacto = JSON.readTree(Files.readString(raiz().resolve(PACTO), StandardCharsets.UTF_8));
        emisor = new EmisorDeAcceso("", "");
        RSAKey publicada = (RSAKey) JWKSet.parse(emisor.jwks()).getKeys().get(0);
        operador = new OperadorQueOrigina(
                NimbusJwtDecoder.withPublicKey(publicada.toRSAPublicKey()).build());
    }

    private static Path raiz() {
        Path p = Path.of("").toAbsolutePath();
        while (p != null && !Files.isRegularFile(p.resolve(PACTO))) {
            p = p.getParent();
        }
        if (p == null) {
            throw new IllegalStateException("No se encontro " + PACTO);
        }
        return p;
    }

    private static String acceso(UUID usuario, String rol) {
        return emisor.emitir(usuario, rol, List.of("VERIFICACION_RESOLVER"), "BASICO", "portal", UUID.randomUUID())
                .token();
    }

    @Test
    @DisplayName("pacto · correcto: el token de acceso que firma identidad acredita a ESE operador con SU rol")
    void elTokenDeAccesoAcredita() {
        UUID quien = UUID.randomUUID();

        var ctx = operador.de(acceso(quien, "BACKOFFICE"));

        assertThat(ctx.usuarioId()).isEqualTo(quien);
        assertThat(ctx.rol()).isEqualTo("BACKOFFICE");
    }

    @Test
    @DisplayName("pacto · limite: BACKOFFICE, CUMPLIMIENTO y AUDITOR (los que nombra el pacto) quedan acreditados")
    void losRolesDelPacto() {
        String identidades = pacto.at("/identidades/OPERADOR").asText();
        for (String rol : List.of("BACKOFFICE", "CUMPLIMIENTO", "AUDITOR")) {
            assertThat(identidades).contains(rol);
            assertThat(operador.de(acceso(UUID.randomUUID(), rol)).rol()).isEqualTo(rol);
        }
    }

    @Test
    @DisplayName("pacto · invalido: el token de alta, la evidencia step-up y un token de otro emisor no acreditan: 403")
    void loQueNoEsUnOperador() {
        UUID quien = UUID.randomUUID();
        var paraKyc = new EmisorParaKyc(emisor);
        String deOtroEmisor = new EmisorDeAcceso("", "")
                .emitir(quien, "BACKOFFICE", List.of(), "BASICO", "portal", UUID.randomUUID())
                .token();
        for (String token : List.of(
                paraKyc.tokenDeAlta(quien, Duration.ofMinutes(30)).token(),
                emisor.emitirEvidencia(quien, "ADMIN", UUID.randomUUID(), "totp", Duration.ofMinutes(5), "aportaya")
                        .token(),
                deOtroEmisor)) {
            assertThatThrownBy(() -> operador.de(token)).isInstanceOf(AccessDeniedException.class);
        }
    }

    @Test
    @DisplayName(
            "pacto · productor: identidad.yaml publica consultarTitulares con Token-Del-Operador obligatorio y cada"
                    + " estado que el pacto usa (200, 400, 403)")
    @SuppressWarnings("unchecked")
    void elPactoEsElContrato() throws Exception {
        Map<String, Object> spec;
        try (var entrada =
                Files.newInputStream(raiz().resolve("servicios/identidad/src/main/resources/openapi/identidad.yaml"))) {
            spec = new Yaml().load(entrada);
        }
        var operacion = (Map<String, Object>)
                ((Map<String, Object>) ((Map<String, Object>) spec.get("paths")).get("/usuarios/titulares/consulta"))
                        .get("post");
        assertThat(operacion.get("operationId")).isEqualTo("consultarTitulares");
        assertThat((List<Map<String, Object>>) operacion.get("parameters")).anySatisfy(p -> assertThat(p)
                .containsEntry("name", "Token-Del-Operador")
                .containsEntry("in", "header")
                .containsEntry("required", true));
        var respuestas = (Map<String, Object>) operacion.get("responses");
        for (JsonNode i : pacto.path("interacciones")) {
            assertThat(respuestas).containsKey(i.at("/respuesta/estado").asText());
        }
    }
}
