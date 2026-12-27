package bo.aportaya.identidad.dominio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class EsperaCrecienteTest {

    private static final EsperaCreciente ESPERA = new EsperaCreciente(5, Duration.ofMinutes(1), Duration.ofHours(1));

    @Test
    @DisplayName("nada hasta el cuarto fallo; del quinto en adelante se duplica, con techo y sin desbordarse")
    void crece() {
        assertThat(ESPERA.tras(0)).isZero();
        assertThat(ESPERA.tras(4)).isZero();
        assertThat(ESPERA.tras(5)).isEqualTo(Duration.ofMinutes(1));
        assertThat(ESPERA.tras(6)).isEqualTo(Duration.ofMinutes(2));
        assertThat(ESPERA.tras(10)).isEqualTo(Duration.ofMinutes(32));
        assertThat(ESPERA.tras(11)).isEqualTo(Duration.ofHours(1));
        assertThat(ESPERA.tras(Integer.MAX_VALUE)).isEqualTo(Duration.ofHours(1));
    }

    @Test
    @DisplayName("un mismo lugar prueba menos de 40 claves en 24 horas (NIST pide no pasar de 100 seguidas)")
    void porDia() {
        int probadas = 0;
        Duration reloj = Duration.ZERO;
        while (reloj.compareTo(Duration.ofHours(24)) < 0) {
            probadas++;
            reloj = reloj.plus(ESPERA.tras(probadas));
        }
        assertThat(probadas).isLessThan(40);
    }

    @Test
    @DisplayName("invalido: sin tope, sin plazo o con el maximo por debajo del primero no se arma")
    void malConfigurada() {
        assertThatThrownBy(() -> new EsperaCreciente(0, Duration.ofMinutes(1), Duration.ofHours(1)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new EsperaCreciente(5, Duration.ZERO, Duration.ofHours(1)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new EsperaCreciente(5, Duration.ofHours(2), Duration.ofHours(1)))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
