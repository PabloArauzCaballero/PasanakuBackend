package bo.aportaya.plataforma.mensajeria.hilos;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import bo.aportaya.plataforma.pruebas.Espera;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * N1 · el cuelgue visto en TEST: en Java 21 {@code Selector.select} va dentro de {@code synchronized}, asi que un
 * consumidor de Kafka en un hilo virtual se queda con su portador. Con 0,5 CPU hay UN portador, y con varios oyentes
 * nadie mas tiene turno: ni HTTP, ni salud, ni el relevo.
 */
class ArranqueHilosKafkaTest {

    /**
     * {@code true} es el peor caso a proposito: aunque un servicio deje encendidos los hilos virtuales, los
     * consumidores y el relevo no pueden ocupar los portadores.
     */
    @ParameterizedTest(name = "spring.threads.virtual.enabled={0}")
    @ValueSource(strings = {"true", "false"})
    @DisplayName("un portador y ocho oyentes: HTTP y salud siguen respondiendo")
    void httpRespondeConOyentes(String virtuales) {
        var propiedades = new ArrayList<>(PropiedadesDeEnsayo.de(
                BaseDePrueba.kafka().getBootstrapServers()));
        propiedades.add("spring.threads.virtual.enabled=" + virtuales);

        try (var servicio = ProcesoDeEnsayo.arrancar(List.of(), propiedades)) {
            esperarArranque(servicio);
            // Los oyentes tardan unos segundos en unirse a su grupo y quedar en `select`.
            pausa(Duration.ofSeconds(15));

            List<String> respuestas = new ArrayList<>();
            for (int i = 0; i < 10; i++) {
                respuestas.add(servicio.pedir("/ping", Duration.ofSeconds(2)));
                respuestas.add(servicio.pedir("/actuator/health/readiness", Duration.ofSeconds(2)));
                pausa(Duration.ofMillis(200));
            }
            long colgadas = respuestas.stream().filter(r -> !r.startsWith("200 ")).count();
            assertThat(colgadas)
                    .as("peticiones sin 200 de %s\n%s", respuestas.size(), colgadas == 0 ? "" : resumen(servicio))
                    .isZero();
        }
    }

    private static void esperarArranque(ProcesoDeEnsayo servicio) {
        try {
            Espera.hasta(Duration.ofSeconds(90), Duration.ofMillis(500), "el servicio arranco", () -> {
                assertThat(servicio.vivo()).as(servicio.cola()).isTrue();
                return servicio.bitacora().contains("Started ServicioDeEnsayo");
            });
        } catch (IllegalStateException nunca) {
            throw new AssertionError(
                    nunca.getMessage() + "\n--- bitacora ---\n" + servicio.cola() + "\n--- hilos ---\n" + resumen(servicio));
        }
    }

    private static String resumen(ProcesoDeEnsayo servicio) {
        String volcado = servicio.volcado();
        int i = volcado.indexOf("Selector");
        return i < 0
                ? volcado.substring(0, Math.min(volcado.length(), 3000))
                : volcado.substring(Math.max(0, i - 1500), Math.min(volcado.length(), i + 1500));
    }

    private static void pausa(Duration cuanto) {
        // Espera por tiempo a proposito: lo que se observa es la AUSENCIA de progreso, no una condicion.
        try {
            Thread.sleep(cuanto);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
