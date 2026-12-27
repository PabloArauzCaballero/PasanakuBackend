package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.garantia.aplicacion.InterruptorDeReemplazoYDisolucion;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class InterruptorDeReemplazoYDisolucionTest {

    @ParameterizedTest
    @CsvSource({"true,true", "TRUE,true", "' true ',true", "false,false", "'',false", "si,false", "1,false"})
    @DisplayName("solo «true» enciende; vacio o mal escrito queda apagado y el servicio arranca igual")
    void soloTrueEnciende(String valor, boolean esperado) {
        assertThat(new InterruptorDeReemplazoYDisolucion(valor).habilitado()).isEqualTo(esperado);
    }
}
