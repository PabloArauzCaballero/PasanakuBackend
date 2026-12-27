package bo.aportaya.plataforma.web.seguridad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.servlet.HandlerExecutionChain;
import org.springframework.web.servlet.HandlerMapping;

/** Condicion 127 · preguntar el permiso antes de recibir no puede esconder un error de armado. */
class PermisoAntesDeRecibirTest {

    private final GuardiaDePermiso guardia = new GuardiaDePermiso(new SesionDeLaPeticion(), new MockEnvironment());

    private boolean admite(HandlerMapping rutas) {
        return new PermisoAntesDeRecibir(() -> rutas, guardia)
                .admite(new MockHttpServletRequest("POST", "/subida"), new MockHttpServletResponse());
    }

    @Test
    @DisplayName("con ruta y sin exigencia de permiso, admite; sin ruta, o si la ruta no admite el metodo, no")
    void segunLaRuta() {
        assertThat(admite(p -> new HandlerExecutionChain("infraestructura"))).isTrue();
        assertThat(admite(p -> null)).isFalse();
        assertThat(admite(p -> {
                    throw new org.springframework.web.HttpRequestMethodNotSupportedException("POST");
                }))
                .isFalse();
    }

    @Test
    @DisplayName("si falta el mapa de rutas, el error se ve: no se toma por un rechazo")
    void elErrorDeArmadoSeVe() {
        var roto = new PermisoAntesDeRecibir(
                () -> {
                    throw new IllegalStateException("dos mapas de rutas");
                },
                guardia);
        assertThatThrownBy(() -> roto.admite(new MockHttpServletRequest(), new MockHttpServletResponse()))
                .hasMessage("dos mapas de rutas");
    }
}
