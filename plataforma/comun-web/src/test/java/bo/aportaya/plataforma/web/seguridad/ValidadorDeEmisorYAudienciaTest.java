package bo.aportaya.plataforma.web.seguridad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.Reloj;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.Jwt;

/**
 * F1.L4.M15 · un token vale solo para el servicio al que va dirigido y solo si lo emitio identidad. Tres niveles:
 * correcto (iss y aud propios), limite (varias audiencias, una de ellas la propia; sesion cerrada con aud correcto) e
 * invalido (aud ajeno, aud ausente, iss ajeno o ausente).
 */
class ValidadorDeEmisorYAudienciaTest {

    private static final Instant AHORA = Instant.parse("2026-12-10T15:05:00Z");

    private final ValidadorDeEmisorYAudiencia validador =
            new ValidadorDeEmisorYAudiencia("aportaya-identidad", "aportaya-nucleo-financiero");

    private static Jwt.Builder base(String sesionId) {
        var b = Jwt.withTokenValue("token")
                .header("alg", "RS256")
                .subject(UUID.randomUUID().toString())
                .claim("rol", "PARTICIPANTE")
                .issuedAt(AHORA.minusSeconds(60))
                .expiresAt(AHORA.plusSeconds(600));
        if (sesionId != null) b.claim("sesion_id", sesionId);
        return b;
    }

    @Test
    @DisplayName("correcto: iss de identidad y aud con la audiencia propia entra")
    void correcto() {
        var jwt = base(null)
                .issuer("aportaya-identidad")
                .audience(List.of("aportaya-nucleo-financiero"))
                .build();

        assertThat(validador.validate(jwt).hasErrors()).isFalse();
    }

    @Test
    @DisplayName("limite: varias audiencias y una es la propia entra; sin la propia, no")
    void variasAudiencias() {
        var con = base(null)
                .issuer("aportaya-identidad")
                .audience(List.of("aportaya-entregas", "aportaya-nucleo-financiero"))
                .build();
        var sin = base(null)
                .issuer("aportaya-identidad")
                .audience(List.of("aportaya-entregas", "aportaya-grupos"))
                .build();

        assertThat(validador.validate(con).hasErrors()).isFalse();
        assertThat(validador.validate(sin).hasErrors()).isTrue();
    }

    @Test
    @DisplayName("invalido: aud de otro servicio, aud ausente, iss ajeno e iss ausente se rechazan con invalid_token")
    void invalidos() {
        var otroServicio = base(null)
                .issuer("aportaya-identidad")
                .audience(List.of("aportaya-entregas"))
                .build();
        var sinAud = base(null).issuer("aportaya-identidad").build();
        var emisorAjeno = base(null)
                .issuer("otro-emisor")
                .audience(List.of("aportaya-nucleo-financiero"))
                .build();
        var sinIss = base(null).audience(List.of("aportaya-nucleo-financiero")).build();

        for (Jwt jwt : List.of(otroServicio, sinAud, emisorAjeno, sinIss)) {
            var resultado = validador.validate(jwt);
            assertThat(resultado.hasErrors()).isTrue();
            assertThat(resultado.getErrors())
                    .extracting(OAuth2Error::getErrorCode)
                    .containsExactly("invalid_token");
        }
    }

    @Test
    @DisplayName("invalido: sin emisor o sin audiencia configurados el servicio no arranca (fail closed)")
    void sinConfiguracionNoArranca() {
        assertThatThrownBy(() -> new ValidadorDeEmisorYAudiencia("aportaya-identidad", ""))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new ValidadorDeEmisorYAudiencia(null, "aportaya-entregas"))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    @DisplayName(
            "encadenado como el decodificador (sin el reloj real): sesion cerrada con aud correcto se rechaza (logout -> retiro 401)")
    void sesionCerradaConAudCorrectoSeRechaza() {
        var lista = new ListaDeRevocaciones();
        UUID sesion = UUID.randomUUID();
        lista.registrar(
                new RevocacionDeSesion(sesion, UUID.randomUUID(), AHORA.minusSeconds(1), AHORA.plusSeconds(900)));
        lista.marcarAlDia();
        OAuth2TokenValidator<Jwt> cadena =
                new DelegatingOAuth2TokenValidator<>(validador, new ValidadorDeRevocacion(lista, Reloj.fijo(AHORA)));

        var cerrada = base(sesion.toString())
                .issuer("aportaya-identidad")
                .audience(List.of("aportaya-nucleo-financiero"))
                .build();
        var viva = base(UUID.randomUUID().toString())
                .issuer("aportaya-identidad")
                .audience(List.of("aportaya-nucleo-financiero"))
                .build();

        assertThat(cadena.validate(cerrada).hasErrors()).isTrue();
        assertThat(cadena.validate(viva).hasErrors()).isFalse();
    }
}
