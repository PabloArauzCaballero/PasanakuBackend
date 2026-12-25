package bo.aportaya.identidad.infraestructura;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import de.mkammerer.argon2.Argon2;
import java.nio.charset.Charset;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Cada calculo Argon2id reserva 64 MB de memoria nativa: con 512 MB de contenedor, cuatro ingresos a la vez mataban a
 * identidad (ensayo de caos del 2026-12-24). El cupo es lo que lo impide.
 */
class Argon2HasheadorCupoTest {

    private final AtomicInteger dentro = new AtomicInteger();
    private final AtomicInteger maximo = new AtomicInteger();

    private boolean calcular() throws InterruptedException {
        maximo.accumulateAndGet(dentro.incrementAndGet(), Math::max);
        try {
            Thread.sleep(30);
            return true;
        } finally {
            dentro.decrementAndGet();
        }
    }

    private int maximoSimultaneo(int cupo) throws Exception {
        Argon2 nativo = mock(Argon2.class);
        when(nativo.verify(anyString(), any(char[].class), any(Charset.class))).thenAnswer(i -> calcular());
        var hasheador = new Argon2Hasheador("pimienta-de-prueba", cupo, nativo);
        try (var hilos = Executors.newFixedThreadPool(8)) {
            var tareas = IntStream.range(0, 8)
                    .<java.util.concurrent.Callable<Boolean>>mapToObj(
                            i -> () -> hasheador.coincide("clave".toCharArray(), "hash"))
                    .toList();
            for (var r : hilos.invokeAll(tareas)) {
                assertThat(r.get()).isTrue();
            }
        }
        return maximo.get();
    }

    @Test
    @DisplayName("limite: con cupo 1, ocho ingresos a la vez calculan de a uno y todos responden")
    void deAUno() throws Exception {
        assertThat(maximoSimultaneo(1)).isEqualTo(1);
    }

    @Test
    @DisplayName("correcto: con cupo 2 nunca hay mas de dos calculos a la vez")
    void deADos() throws Exception {
        assertThat(maximoSimultaneo(2)).isLessThanOrEqualTo(2);
    }
}
