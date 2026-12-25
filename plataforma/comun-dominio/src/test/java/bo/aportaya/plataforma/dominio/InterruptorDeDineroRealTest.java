package bo.aportaya.plataforma.dominio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

/** Tres niveles del contrato del interruptor de dinero real (D30, regla 65). */
class InterruptorDeDineroRealTest {

    @Test
    @DisplayName("correcto: false apaga y true enciende; true deja pasar la operacion real")
    void correcto() {
        assertThat(InterruptorDeDineroReal.desde("false").habilitado()).isFalse();
        assertThat(InterruptorDeDineroReal.desde(" TRUE ").habilitado()).isTrue();
        assertThatCode(() -> InterruptorDeDineroReal.desde("true").exigirHabilitado("cobro"))
                .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("limite: apagado, la operacion real se niega con AP-CU99-07 y nombra la operacion, no datos")
    void apagadoSeNiega() {
        assertThatThrownBy(() -> InterruptorDeDineroReal.apagado().exigirHabilitado("cobro"))
                .isInstanceOfSatisfying(ErrorDeNegocio.class, e -> {
                    assertThat(e.codigo().valor()).isEqualTo("AP-CU99-07");
                    assertThat(e.detalle()).containsEntry("operacion", "cobro");
                });
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"  ", "1", "on", "yes", "si", "verdadero", "tru"})
    @DisplayName("invalido: ausente, vacio o con otra forma aborta el arranque nombrando la propiedad")
    void invalido(String valor) {
        assertThatThrownBy(() -> InterruptorDeDineroReal.desde(valor))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("aportaya.dinero-real.habilitado");
    }

    @Test
    @DisplayName("invalido: un valor largo no se vuelca entero al mensaje")
    void valorLargoNoSeEco() {
        assertThatThrownBy(() -> InterruptorDeDineroReal.desde("x".repeat(200)))
                .hasMessageContaining("ilegible")
                .hasMessageNotContaining("xxxxxxxxxxxxxxxxxxxxxxxxx");
    }
}
