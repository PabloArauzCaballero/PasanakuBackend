package bo.aportaya.auditoria.dominio;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** The HMAC of the platform receiver: correct, boundary and invalid levels of its contract. Synthetic secrets. */
class FirmaDeRegistroTest {

    private static final String SECRETO = "secreto-sintetico-de-prueba";
    private static final String CARGA = "{\"claveEvento\":\"x\"}";

    @Test
    @DisplayName("correcto · la firma de la misma carga con el mismo secreto se acepta")
    void firmaValida() {
        assertThat(FirmaDeRegistro.firmaValida(CARGA, FirmaDeRegistro.firmar(CARGA, SECRETO), SECRETO))
                .isTrue();
    }

    @Test
    @DisplayName("correcto · coincide con un vector conocido (openssl dgst -sha256 -hmac key)")
    void vectorConocido() {
        // RFC 4231-style check computed with: printf 'The quick brown fox jumps over the lazy dog' | openssl dgst
        // -sha256 -hmac key
        assertThat(FirmaDeRegistro.firmar("The quick brown fox jumps over the lazy dog", "key"))
                .isEqualTo("f7bc83f430538424b13298e6aa6fb143ef4d59a14946175997479dbc2d1a3cd8");
    }

    @Test
    @DisplayName("invalido · carga alterada, otro secreto, firma en mayusculas o ausente: se rechaza")
    void firmasInvalidas() {
        String firma = FirmaDeRegistro.firmar(CARGA, SECRETO);
        assertThat(FirmaDeRegistro.firmaValida(CARGA + " ", firma, SECRETO)).isFalse();
        assertThat(FirmaDeRegistro.firmaValida(CARGA, FirmaDeRegistro.firmar(CARGA, "otro"), SECRETO))
                .isFalse();
        assertThat(FirmaDeRegistro.firmaValida(CARGA, firma.toUpperCase(), SECRETO))
                .isFalse();
        assertThat(FirmaDeRegistro.firmaValida(CARGA, null, SECRETO)).isFalse();
    }

    @Test
    @DisplayName("invalido · sin secreto configurado se rechaza todo, vacio o en blanco")
    void sinSecreto() {
        String cualquiera = FirmaDeRegistro.firmar(CARGA, SECRETO);
        assertThat(FirmaDeRegistro.firmaValida(CARGA, cualquiera, "")).isFalse();
        assertThat(FirmaDeRegistro.firmaValida(CARGA, cualquiera, " ")).isFalse();
        assertThat(FirmaDeRegistro.firmaValida(CARGA, "a".repeat(64), null)).isFalse();
    }

    @Test
    @DisplayName("limite · la ventana admite exactamente 10 minutos hacia los dos lados y nada mas")
    void ventana() {
        Instant ahora = Instant.parse("2026-12-12T12:00:00Z");
        assertThat(FirmaDeRegistro.dentroDeLaVentana(ahora.minus(Duration.ofMinutes(10)), ahora))
                .isTrue();
        assertThat(FirmaDeRegistro.dentroDeLaVentana(ahora.plus(Duration.ofMinutes(10)), ahora))
                .isTrue();
        assertThat(FirmaDeRegistro.dentroDeLaVentana(ahora.minus(Duration.ofSeconds(601)), ahora))
                .isFalse();
        assertThat(FirmaDeRegistro.dentroDeLaVentana(ahora.plus(Duration.ofSeconds(601)), ahora))
                .isFalse();
        assertThat(FirmaDeRegistro.dentroDeLaVentana(null, ahora)).isFalse();
    }
}
