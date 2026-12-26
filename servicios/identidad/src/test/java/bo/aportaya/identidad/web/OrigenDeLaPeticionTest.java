package bo.aportaya.identidad.web;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.mock.web.MockHttpServletRequest;

/** De que IP viene un ingreso: la que escribe el gateway, y solo si quien se conecto esta en la red interna. */
class OrigenDeLaPeticionTest {

    @ParameterizedTest(name = "{0} con X-Real-IP «{1}» → {2}")
    @DisplayName("la IP real vale solo desde la red interna y solo si es una direccion")
    @CsvSource({
        "172.18.0.5, 203.0.113.9, 203.0.113.9",
        "10.0.3.1, 2001:db8::7, 2001:db8::7",
        "127.0.0.1, , 127.0.0.1",
        "172.18.0.5, , 172.18.0.5",
        "198.51.100.4, 203.0.113.9, 198.51.100.4",
        "172.18.0.5, un-nombre.ejemplo.invalid, 172.18.0.5",
        "172.18.0.5, 999.1.1.1, 172.18.0.5",
        "172.18.0.5, '203.0.113.9, 10.0.0.1', 172.18.0.5",
        "172.18.0.5, abc, 172.18.0.5",
    })
    void real(String conexion, String declarada, String esperada) {
        var peticion = new MockHttpServletRequest();
        peticion.setRemoteAddr(conexion);
        if (declarada != null) {
            peticion.addHeader("X-Real-IP", declarada);
        }
        assertThat(OrigenDeLaPeticion.real(peticion)).isEqualTo(esperada);
    }
}
