package bo.aportaya.plataforma.mensajeria.hilos;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import bo.aportaya.plataforma.pruebas.Espera;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.kafka.config.KafkaListenerEndpointRegistry;
import org.springframework.kafka.listener.MessageListenerContainer;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

/** N1 · lo que un servicio hereda sin declararlo, mirado dentro del contexto de Spring. */
class ArranqueEnProcesoTest {

    @Test
    @DisplayName("aun con los hilos virtuales encendidos, oyentes y tareas van en hilos de plataforma")
    void heredaHilosDePlataforma() throws Exception {
        String[] argumentos = java.util.stream.Stream.concat(
                        PropiedadesDeEnsayo.de(BaseDePrueba.kafka().getBootstrapServers()).stream(),
                        java.util.stream.Stream.of("server.port=0", "spring.threads.virtual.enabled=true"))
                .map(p -> "--" + p)
                .toArray(String[]::new);

        try (ConfigurableApplicationContext contexto = SpringApplication.run(ServicioDeEnsayo.class, argumentos)) {
            var oyentes = contexto.getBean(KafkaListenerEndpointRegistry.class).getListenerContainers();
            Espera.hasta(Duration.ofSeconds(30), Duration.ofMillis(200), "oyentes en marcha", () -> oyentes.stream()
                    .allMatch(MessageListenerContainer::isRunning));

            var programado = new CompletableFuture<Boolean>();
            contexto.getBean(ThreadPoolTaskScheduler.class)
                    .execute(() -> programado.complete(Thread.currentThread().isVirtual()));
            assertThat(programado.get(5, TimeUnit.SECONDS)).isFalse();
            assertThat(oyentes).allSatisfy(o -> {
                var hilo = new CompletableFuture<Boolean>();
                o.getContainerProperties()
                        .getListenerTaskExecutor()
                        .execute(() -> hilo.complete(Thread.currentThread().isVirtual()));
                assertThat(hilo.get(5, TimeUnit.SECONDS)).isFalse();
            });
            assertThat(contexto.getEnvironment().getProperty("server.tomcat.threads.max"))
                    .isEqualTo("50");
        }
    }
}
