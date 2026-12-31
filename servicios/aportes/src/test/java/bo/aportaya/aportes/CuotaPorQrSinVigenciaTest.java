package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.aportes.aplicacion.CU21OfrecerCuotaPorQr;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** El interruptor y su vigencia: encendido sin plazo no arranca; apagado no lo pide. */
class CuotaPorQrSinVigenciaTest {

    private static void armar(boolean habilitado, String vigencia) {
        new CU21OfrecerCuotaPorQr(null, null, null, null, null, null, null, null, habilitado, vigencia, "QR_TEST");
    }

    @Test
    @DisplayName("correcto y limite · apagado sin vigencia arranca; encendido con PT30M tambien")
    void arranca() {
        assertThatCode(() -> armar(false, "")).doesNotThrowAnyException();
        assertThatCode(() -> armar(true, "PT30M")).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("invalido · encendido sin vigencia, en cero o negativa no arranca")
    void noArranca() {
        for (String vigencia : new String[] {"", " ", "PT0S", "-PT1M"}) {
            assertThatThrownBy(() -> armar(true, vigencia))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("vigencia");
        }
    }
}
