package bo.aportaya.nucleofinanciero.aplicacion;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** CU-51 · el motivo dice lo que paso y nada mas. */
class MotivoDelDescuadreTest {

    @ParameterizedTest(name = "{0} excepciones, custodia cuadrada {1}")
    @CsvSource(
            delimiter = '|',
            value = {
                "0|false|La custodia no cuadra.",
                "1|true|Queda 1 excepción de conciliación abierta.",
                "2|true|Quedan 2 excepciones de conciliación abiertas.",
                "2|false|Quedan 2 excepciones de conciliación abiertas y la custodia no cuadra."
            })
    void motivo(int excepciones, boolean custodiaCuadrada, String esperado) {
        assertThat(CU51EjecutarCierreDiario.motivoDelDescuadre(excepciones, custodiaCuadrada))
                .isEqualTo(esperado);
    }
}
