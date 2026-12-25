package bo.aportaya.identidad.web;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.mock.web.MockHttpServletRequest;

class OrigenDeLaPeticionTest {

    @ParameterizedTest(name = "{0} → {1}")
    @CsvSource({
        "181.115.1.2,181.115.1.2",
        "2001:db8::1,2001:db8:0:0:0:0:0:1",
        "999.1.1.1,10.0.0.9",
        "dead.beef,10.0.0.9",
        "'1.1.1.1, 2.2.2.2',10.0.0.9",
        "'',10.0.0.9"
    })
    @DisplayName("la direccion que calculo el gateway; si no es una direccion, la de la conexion")
    void real(String cabecera, String esperada) {
        var peticion = new MockHttpServletRequest();
        peticion.setRemoteAddr("10.0.0.9");
        peticion.addHeader("X-Real-IP", cabecera);
        assertThat(OrigenDeLaPeticion.real(peticion)).isEqualTo(esperada);
    }
}
