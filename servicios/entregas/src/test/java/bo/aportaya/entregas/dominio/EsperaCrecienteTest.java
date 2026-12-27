package bo.aportaya.entregas.dominio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.stream.IntStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class EsperaCrecienteTest {

    private static final EsperaCreciente ESPERA = new EsperaCreciente(Duration.ofMinutes(5), Duration.ofHours(1), 6);

    @Test
    @DisplayName("correcto: 5, 10, 20, 40 minutos y despues una hora, sin pasarse aunque lleve miles de intentos")
    void crece() {
        assertThat(IntStream.of(1, 2, 3, 4, 5, 6, 100_000)
                        .mapToObj(ESPERA::tras)
                        .map(Duration::toMinutes))
                .containsExactly(5L, 10L, 20L, 40L, 60L, 60L, 60L);
    }

    @Test
    @DisplayName("limite: el quinto intento va en silencio y el sexto queda a la vista")
    void aLaVista() {
        assertThat(ESPERA.aLaVista(5)).isFalse();
        assertThat(ESPERA.aLaVista(6)).isTrue();
    }

    @Test
    @DisplayName("invalido: una espera de cero, o una maxima menor que la primera, no arranca")
    void malConfigurada() {
        assertThatThrownBy(() -> new EsperaCreciente(Duration.ZERO, Duration.ofHours(1), 6))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new EsperaCreciente(Duration.ofHours(2), Duration.ofHours(1), 6))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
