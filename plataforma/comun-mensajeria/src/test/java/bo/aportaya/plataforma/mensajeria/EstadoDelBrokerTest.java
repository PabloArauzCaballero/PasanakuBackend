package bo.aportaya.plataforma.mensajeria;

import static org.assertj.core.api.Assertions.assertThat;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.io.IOException;
import java.net.ServerSocket;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** N1 · el sondeo al broker: gratis mientras contesta, espaciado mientras no, y visible en una metrica. */
class EstadoDelBrokerTest {

    private final AtomicBoolean contesta = new AtomicBoolean();
    private final AtomicInteger sondeos = new AtomicInteger();
    private final SimpleMeterRegistry metricas = new SimpleMeterRegistry();
    private final EstadoDelBroker estado = new EstadoDelBroker(
            () -> {
                sondeos.incrementAndGet();
                return contesta.get();
            },
            Duration.ofSeconds(30),
            metricas);

    @Test
    @DisplayName("con el broker sano solo sondea una vez")
    void sanoNoVuelveASondear() {
        contesta.set(true);
        assertThat(estado.disponible()).isTrue();
        assertThat(estado.disponible()).isTrue();
        assertThat(sondeos).hasValue(1);
        assertThat(metricas.get(EstadoDelBroker.METRICA).gauge().value()).isEqualTo(1);
    }

    @Test
    @DisplayName("caido, no sondea antes de que venza la espera; comprobar() sondea ya y detecta la vuelta")
    void caidoEspacia() {
        assertThat(estado.disponible()).isFalse();
        assertThat(estado.disponible()).isFalse();
        assertThat(sondeos).hasValue(1);
        assertThat(estado.comprobar()).isFalse();
        assertThat(metricas.get(EstadoDelBroker.METRICA).gauge().value()).isZero();
        contesta.set(true);
        assertThat(estado.comprobar()).isTrue();
        assertThat(estado.disponible()).isTrue();
    }

    @Test
    @DisplayName("el TCP previo: quien escucha si, puerto cerrado y nombre que no resuelve no")
    void tcpPrevio() throws IOException {
        int cerrado;
        try (ServerSocket libre = new ServerSocket(0)) {
            assertThat(EstadoDelBroker.hayQuienEscuche("PLAINTEXT://localhost:" + libre.getLocalPort()))
                    .isTrue();
            assertThat(EstadoDelBroker.hayQuienEscuche(List.of("sin-puerto", "localhost:" + libre.getLocalPort())))
                    .isTrue();
            cerrado = libre.getLocalPort();
        }
        assertThat(EstadoDelBroker.hayQuienEscuche("localhost:" + cerrado)).isFalse();
        assertThat(EstadoDelBroker.hayQuienEscuche("no-existe.invalid:9092,localhost:noesnumero"))
                .isFalse();
        assertThat(EstadoDelBroker.sondaDe(java.util.Map.of("bootstrap.servers", "localhost:" + cerrado))
                        .getAsBoolean())
                .isFalse();
    }
}
