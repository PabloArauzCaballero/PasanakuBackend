package bo.aportaya.plataforma.web.seguridad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;

/**
 * H10.S2.M2: un {@code Authorization} inservible no tumba una ruta {@code @Publico}, y sigue tumbando una cerrada.
 * Tres niveles del contrato del resolvedor: correcto, limite e invalido.
 */
class BearerQueNoTumbaLasRutasAbiertasTest {

    private static final String RUTA_ABIERTA = "/usuarios/verificaciones/correo/x/borrador";
    private static final String RUTA_CERRADA = "/billetera/cuentas/propia";

    private BearerQueNoTumbaLasRutasAbiertas resolvedor;

    @BeforeEach
    void preparar() {
        LoQueEstaAbierto abierto = mock(LoQueEstaAbierto.class);
        when(abierto.abierta(any()))
                .thenAnswer(i -> RUTA_ABIERTA.equals(((MockHttpServletRequest) i.getArgument(0)).getRequestURI()));
        JwtDecoder decodificador = token -> {
            if ("vigente".equals(token)) {
                return Jwt.withTokenValue(token)
                        .header("alg", "none")
                        .subject("u")
                        .build();
            }
            throw new BadJwtException("vencido o revocado");
        };
        resolvedor = new BearerQueNoTumbaLasRutasAbiertas(abierto, decodificador);
    }

    private static MockHttpServletRequest peticion(String ruta, String autorizacion) {
        var p = new MockHttpServletRequest("PUT", ruta);
        if (autorizacion != null) {
            p.addHeader("Authorization", autorizacion);
        }
        return p;
    }

    @Test
    @DisplayName("correcto: ruta abierta con token vigente lo conserva (hay rutas que aceptan la sesion propia)")
    void tokenVigenteEnRutaAbiertaSeConserva() {
        assertThat(resolvedor.resolve(peticion(RUTA_ABIERTA, "Bearer vigente"))).isEqualTo("vigente");
    }

    @Test
    @DisplayName("correcto: ruta cerrada con token vigente lo entrega tal cual")
    void tokenVigenteEnRutaCerrada() {
        assertThat(resolvedor.resolve(peticion(RUTA_CERRADA, "Bearer vigente"))).isEqualTo("vigente");
    }

    @Test
    @DisplayName("limite: sin cabecera, nada que resolver en ninguna de las dos")
    void sinCabecera() {
        assertThat(resolvedor.resolve(peticion(RUTA_ABIERTA, null))).isNull();
        assertThat(resolvedor.resolve(peticion(RUTA_CERRADA, null))).isNull();
    }

    @Test
    @DisplayName("limite: «Bearer » vacio en ruta abierta se ignora")
    void bearerVacioEnRutaAbiertaSeIgnora() {
        assertThat(resolvedor.resolve(peticion(RUTA_ABIERTA, "Bearer "))).isNull();
    }

    @Test
    @DisplayName("invalido: token vencido/revocado en ruta ABIERTA se ignora (la peticion sigue anonima)")
    void tokenInservibleEnRutaAbiertaSeIgnora() {
        assertThat(resolvedor.resolve(peticion(RUTA_ABIERTA, "Bearer vencido"))).isNull();
    }

    @Test
    @DisplayName("invalido: token vencido en ruta CERRADA sigue pasando al validador, que responde 401")
    void tokenInservibleEnRutaCerradaSigueSiendoRechazado() {
        assertThat(resolvedor.resolve(peticion(RUTA_CERRADA, "Bearer vencido"))).isEqualTo("vencido");
    }

    @Test
    @DisplayName("invalido: «Bearer » vacio en ruta CERRADA sigue siendo error de autenticacion")
    void bearerVacioEnRutaCerradaSigueFallando() {
        assertThatThrownBy(() -> resolvedor.resolve(peticion(RUTA_CERRADA, "Bearer ")))
                .isInstanceOf(OAuth2AuthenticationException.class);
    }
}
