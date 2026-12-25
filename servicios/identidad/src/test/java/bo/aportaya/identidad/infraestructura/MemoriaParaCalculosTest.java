package bo.aportaya.identidad.infraestructura;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class MemoriaParaCalculosTest {

    @Test
    @DisplayName("limite: entran los que caben en lo que Java no puede tomar, menos el margen")
    void cuantosEntran() {
        assertThat(new MemoriaParaCalculos(1024, 512, 256).entran()).isEqualTo(4);
        assertThat(new MemoriaParaCalculos(1023, 512, 256).entran()).isEqualTo(3);
        assertThat(new MemoriaParaCalculos(512, 512, 256).entran()).isZero();
    }

    @Test
    @DisplayName("invalido: pedir mas de los que entran impide arrancar y dice que variable corregir")
    void noArranca() {
        var memoria = new MemoriaParaCalculos(1024, 512, 256);
        assertThatCode(() -> memoria.exigirQueEntren(4)).doesNotThrowAnyException();
        assertThatThrownBy(() -> memoria.exigirQueEntren(5))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("IDENTIDAD_INGRESOS_A_LA_VEZ=5");
    }

    @Test
    @DisplayName("invalido: tantos ingresos como conexiones impide arrancar; con una de sobra, no")
    void siempreSobraUnaConexion() {
        assertThatCode(() -> ConfiguracionDeTurnosDeCalculo.exigirQueSobreUna(4, 5))
                .doesNotThrowAnyException();
        assertThatThrownBy(() -> ConfiguracionDeTurnosDeCalculo.exigirQueSobreUna(5, 5))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("conexiones");
    }

    @Test
    @DisplayName("correcto: la del proceso se lee de verdad")
    void delProceso() {
        var memoria = MemoriaParaCalculos.delProceso(100);
        assertThat(memoria.limiteMib()).isPositive();
        assertThat(memoria.javaMib()).isEqualTo(Runtime.getRuntime().maxMemory() / 1024 / 1024);
    }
}
