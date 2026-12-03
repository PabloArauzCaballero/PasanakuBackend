package bo.aportaya.entregas;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.entregas.aplicacion.ExigenciaDeStepUp;
import bo.aportaya.entregas.dominio.puertos.EvidenciaDeStepUp.Atadura;
import bo.aportaya.entregas.infraestructura.EvidenciaDeStepUpJwt;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

/**
 * R10-26 · prueba de contrato del lado CONSUMIDOR (regla 98.1.4) de la evidencia step-up que entregas exige para
 * verificar o revisar (P-25 / P-25b) una cuenta destino: {@code contratos/pactos/identidad-entregas-step-up-verificar-
 * cuenta-destino.json}. Fija lo que entregas consume: acto {@code VERIFICAR_CUENTA_DESTINO}, audiencia
 * {@code aportaya-entregas}, recurso = la cuenta, SIN monto ni moneda. El acto y la audiencia se leen del PACTO, no se
 * copian: si alguien cambia el pacto o el validador sin el otro, esta prueba se pone roja.
 *
 * <p>Lado PRODUCTOR pendiente: identidad no emite este acto todavia (R10-26, lo hace EJEC-13 en otra rama). Quien firma
 * aca es el DOBLE declarado {@link EmisorDeEvidenciaDeOperador} (regla 65); el validador es el de produccion
 * ({@link EvidenciaDeStepUpJwt} contra un JWKS por HTTP). Tres niveles: correcto (los claims del pacto pasan), limite
 * (la misma evidencia contra OTRA cuenta no pasa) e invalido (con monto, con moneda, otra audiencia, otro acto).
 */
class StepUpVerificarCuentaDestinoContratoTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static EmisorDeEvidenciaDeOperador emisor;
    private static EvidenciaDeStepUpJwt validador;
    private static JsonNode pacto;

    @BeforeAll
    static void armar() throws IOException {
        pacto = JSON.readTree(Files.readString(
                raiz().resolve("contratos/pactos/identidad-entregas-step-up-verificar-cuenta-destino.json"),
                StandardCharsets.UTF_8));
        emisor = new EmisorDeEvidenciaDeOperador();
        String audiencia = pacto.at("/ejemplo/aud/0").asText();
        validador = new EvidenciaDeStepUpJwt(
                NimbusJwtDecoder.withJwkSetUri(emisor.jwksUri().toString()).build(), audiencia);
    }

    @AfterAll
    static void cerrar() {
        emisor.close();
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

    private static String acto() {
        return pacto.at("/claims/acto").asText();
    }

    /** Lo que entregas espera al validar: el acto del pacto, la cuenta, y nada de plata. */
    private static Atadura esperada(UUID cuenta) {
        return new Atadura(acto(), cuenta, null, null);
    }

    @Test
    @DisplayName("el pacto fija el acto, la audiencia propia de entregas y que el recurso es la cuenta, sin monto ni"
            + " moneda; y es el mismo acto que exige el caso de uso")
    void elPactoEsElQueEntregasExige() {
        assertThat(acto()).isEqualTo(ExigenciaDeStepUp.Acto.VERIFICAR_CUENTA_DESTINO.name());
        assertThat(pacto.at("/ejemplo/aud/0").asText()).isEqualTo(EmisorDeEvidenciaDeOperador.AUD);
        assertThat(pacto.at("/claims/proposito").asText()).isEqualTo("ADMIN");
        assertThat(pacto.at("/claims/acr").asText()).isEqualTo("mfa");
        var exige = new ArrayList<String>();
        pacto.get("consumidorExige").forEach(n -> exige.add(n.asText()));
        assertThat(exige).contains("acto", "recurso", "aud", "jti", "sub").doesNotContain("monto", "moneda");
        assertThat(pacto.get("ejemplo").has("monto")).isFalse();
        assertThat(pacto.get("ejemplo").has("moneda")).isFalse();
    }

    @Test
    @DisplayName("CORRECTO · una evidencia con los claims del pacto (acto, audiencia, recurso = la cuenta, sin monto)"
            + " la acepta el validador de produccion")
    void evidenciaDelPactoPasa() {
        UUID operador = UUID.randomUUID();
        UUID cuenta = UUID.randomUUID();
        String jwt = emisor.correcta(operador, new EmisorDeEvidenciaDeOperador.Firma(acto(), cuenta, null, null));

        assertThat(validador.validar(operador, jwt, esperada(cuenta))).isPresent();
    }

    @Test
    @DisplayName("LIMITE · la evidencia de una cuenta no sirve para otra (el recurso es la cuenta, no el operador)")
    void otraCuentaNoPasa() {
        UUID operador = UUID.randomUUID();
        String jwt =
                emisor.correcta(operador, new EmisorDeEvidenciaDeOperador.Firma(acto(), UUID.randomUUID(), null, null));

        assertThat(validador.validar(operador, jwt, esperada(UUID.randomUUID())))
                .isEmpty();
    }

    @Test
    @DisplayName("INVALIDO · con monto, con moneda, de la audiencia de nucleo o de otro acto: el validador la rechaza")
    void fueraDelPactoNoPasa() {
        UUID operador = UUID.randomUUID();
        UUID cuenta = UUID.randomUUID();

        String conMonto =
                emisor.correcta(operador, new EmisorDeEvidenciaDeOperador.Firma(acto(), cuenta, "0.00", "BOB"));
        String soloMoneda =
                emisor.correcta(operador, new EmisorDeEvidenciaDeOperador.Firma(acto(), cuenta, null, "BOB"));
        String otraAudiencia =
                emisor.otraAudiencia(operador, new EmisorDeEvidenciaDeOperador.Firma(acto(), cuenta, null, null));
        String otroActo = emisor.correcta(
                operador, new EmisorDeEvidenciaDeOperador.Firma("AUTORIZAR_ENTREGA", cuenta, null, null));

        assertThat(validador.validar(operador, conMonto, esperada(cuenta))).isEmpty();
        assertThat(validador.validar(operador, soloMoneda, esperada(cuenta))).isEmpty();
        assertThat(validador.validar(operador, otraAudiencia, esperada(cuenta))).isEmpty();
        assertThat(validador.validar(operador, otroActo, esperada(cuenta))).isEmpty();
    }
}
