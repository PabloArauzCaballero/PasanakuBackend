package bo.aportaya.conversaciones.infraestructura;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.conversaciones.infraestructura.soporte.SegundoFactorDeReclamoPorJwt;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;

/** La atadura de la evidencia: cualquier claim cambiado la rechaza. La firma la prueba el decodificador comun. */
class SegundoFactorDeReclamoPorJwtTest {

    private static final UUID QUIEN = UUID.randomUUID();
    private static final UUID RECLAMO = UUID.randomUUID();

    private static Map<String, Object> buena() {
        return new HashMap<>(Map.of(
                "iss", "aportaya-identidad",
                "aud", List.of("aportaya-conversaciones"),
                "sub", QUIEN.toString(),
                "proposito", "ADMIN",
                "acr", "mfa",
                "acto", "CONFIRMAR_RECLAMO_DE_ENTREGA",
                "recurso", RECLAMO.toString(),
                "monto", "150.00",
                "moneda", "BOB",
                "exp", Instant.now().plusSeconds(60)));
    }

    private static boolean confirma(Map<String, Object> claims) {
        var factor = new SegundoFactorDeReclamoPorJwt(
                token -> Jwt.withTokenValue(token)
                        .header("alg", "none")
                        .claims(c -> c.putAll(claims))
                        .build(),
                "aportaya-conversaciones");
        return factor.confirma("evidencia", QUIEN, RECLAMO, new BigDecimal("150.00"), "BOB");
    }

    @Test
    @DisplayName("correcto · la evidencia atada a este reclamo vale")
    void correcta() {
        assertThat(confirma(buena())).isTrue();
    }

    @Test
    @DisplayName("invalido · otro emisor, servicio, persona, acto, reclamo, importe, moneda, sin mfa o vencida")
    void cambiada() {
        Map<String, Object> cambios = Map.of(
                "iss", "otro",
                "aud", List.of("aportaya-entregas"),
                "sub", UUID.randomUUID().toString(),
                "proposito", "RETIRO",
                "acr", "pwd",
                "acto", "AUTORIZAR_ENTREGA",
                "recurso", UUID.randomUUID().toString(),
                "monto", "150.01",
                "moneda", "USD",
                "exp", Instant.now().minusSeconds(1));
        cambios.forEach((claim, valor) -> {
            var claims = buena();
            claims.put(claim, valor);
            assertThat(confirma(claims)).as(claim).isFalse();
        });
    }
}
