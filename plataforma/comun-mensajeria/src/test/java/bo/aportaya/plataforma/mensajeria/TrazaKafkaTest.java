package bo.aportaya.plataforma.mensajeria;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import net.javacrumbs.shedlock.core.LockProvider;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.slf4j.MDC;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.kafka.KafkaAutoConfiguration;
import org.springframework.boot.convert.ApplicationConversionService;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.core.KafkaTemplate;

/**
 * B-28 / B5 · el {@code trace_id} del evento llega al MDC del hilo del {@code @KafkaListener}.
 *
 * <p>El recorrido de punta a punta (EJEC-5) vio la cabecera {@code trace_id} en el evento y, en el consumidor,
 * {@code traza=sin-traza}. Esta prueba arma el contexto como lo arma cualquier servicio — la auto-configuracion de
 * Kafka de Spring Boot mas {@link ConfiguracionMensajeria} — contra un broker real, y mira el MDC DENTRO del
 * listener. No hay dobles: si la fabrica de listeners no recibe el interceptor, el MDC llega vacio.
 *
 * <p>{@code @Timeout(120s)}: arranca un broker real (Testcontainers) y espera la union al grupo de consumo, que tarda
 * mas que el tope global de 5 s de las pruebas unitarias.
 */
@Timeout(value = 120, unit = TimeUnit.SECONDS)
class TrazaKafkaTest {

    private static final String TOPICO = "prueba.traza." + UUID.randomUUID();
    static final BlockingQueue<String> VISTAS = new LinkedBlockingQueue<>();

    @Configuration
    static class Escucha {

        /** ShedLock lo exige (@EnableSchedulerLock); esta prueba no programa nada. */
        @Bean
        LockProvider lockProvider() {
            return configuracion -> Optional.empty();
        }

        @Bean
        Oyente oyente() {
            return new Oyente();
        }
    }

    static class Oyente {
        @KafkaListener(topics = "#{T(bo.aportaya.plataforma.mensajeria.TrazaKafkaTest).topico()}", groupId = "traza")
        void recibir(String valor) {
            VISTAS.add(MDC.get("trazaId") + "|" + MDC.get("correlationId"));
        }
    }

    public static String topico() {
        return TOPICO;
    }

    @Test
    @DisplayName(
            "B-28: Dado un evento con trace_id · Cuando un @KafkaListener lo procesa · Entonces el MDC del hilo lleva esa traza")
    void elListenerVeLaTrazaDelEvento() {
        var kafka = BaseDePrueba.kafka();
        new ApplicationContextRunner()
                // Lo que tiene cada servicio real (SpringApplication): sin esto, @Value Duration no se convierte.
                .withInitializer(
                        c -> c.getBeanFactory().setConversionService(ApplicationConversionService.getSharedInstance()))
                .withConfiguration(AutoConfigurations.of(KafkaAutoConfiguration.class, ConfiguracionMensajeria.class))
                .withUserConfiguration(Escucha.class)
                .withPropertyValues(
                        "spring.kafka.bootstrap-servers=" + kafka.getBootstrapServers(),
                        "spring.kafka.consumer.auto-offset-reset=earliest",
                        "aportaya.esquema=prueba",
                        "aportaya.outbox.habilitado=false")
                .run(contexto -> {
                    assertThat(contexto).hasNotFailed();
                    @SuppressWarnings("unchecked")
                    KafkaTemplate<Object, Object> plantilla = contexto.getBean(KafkaTemplate.class);
                    String traza = UUID.randomUUID().toString();
                    String correlacion = UUID.randomUUID().toString();
                    var registro = new ProducerRecord<Object, Object>(TOPICO, "clave", "{}");
                    registro.headers().add("trace_id", traza.getBytes(StandardCharsets.UTF_8));
                    registro.headers().add("correlation_id", correlacion.getBytes(StandardCharsets.UTF_8));
                    plantilla.send(registro).get(30, TimeUnit.SECONDS);

                    String visto = VISTAS.poll(60, TimeUnit.SECONDS);
                    assertThat(visto).as("el listener recibio el mensaje").isNotNull();
                    assertThat(visto).isEqualTo(traza + "|" + correlacion);
                });
    }
}
