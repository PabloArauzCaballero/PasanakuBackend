package bo.aportaya.identidad.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.function.Function;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

/** ADR-100: nada que venga de la pasarela entra, diga lo que diga su X-Real-IP. */
class FiltroDeLaPasarelaTest {

    private static final Function<String, InetAddress[]> RESOLVER = nombre -> {
        try {
            return new InetAddress[] {InetAddress.getByName("172.30.0.2")};
        } catch (UnknownHostException imposible) {
            throw new IllegalStateException(imposible);
        }
    };

    @ParameterizedTest(name = "pasarela en «{0}», conexion {1} → {2}")
    @DisplayName("lo que viene de la pasarela se rechaza y lo demas sigue")
    @CsvSource({
        "http://openwa:3000, 172.30.0.2, 403",
        "http://openwa:3000, 172.30.0.3, 200",
        "'', 172.30.0.2, 200",
    })
    void rechazaALaPasarela(String url, String conexion, int estado) throws Exception {
        var pedido = new MockHttpServletRequest();
        pedido.setRemoteAddr(conexion);
        pedido.addHeader("X-Real-IP", "203.0.113.9");
        var respuesta = new MockHttpServletResponse();
        var cadena = new MockFilterChain();

        new FiltroDeLaPasarela(url, RESOLVER).doFilter(pedido, respuesta, cadena);

        assertThat(respuesta.getStatus()).isEqualTo(estado);
        assertThat(cadena.getRequest() == null).isEqualTo(estado == 403);
    }
}
