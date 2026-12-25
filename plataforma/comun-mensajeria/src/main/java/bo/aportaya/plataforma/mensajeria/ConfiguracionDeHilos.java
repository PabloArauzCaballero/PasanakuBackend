package bo.aportaya.plataforma.mensajeria;

import io.micrometer.core.instrument.MeterRegistry;
import java.time.Duration;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.core.env.Environment;
import org.springframework.core.task.SimpleAsyncTaskExecutor;
import org.springframework.kafka.config.AbstractKafkaListenerContainerFactory;
import org.springframework.kafka.config.KafkaListenerEndpointRegistry;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

/**
 * N1 (ADR-076) · en Java 21 {@code Selector.select} esta dentro de {@code synchronized}: un consumidor de Kafka en un
 * hilo virtual no suelta su portador, y con 0,5 CPU hay uno solo. Aca se fija, para todo servicio y aunque alguien
 * vuelva a encender {@code spring.threads.virtual.enabled}, que los oyentes y las tareas programadas corran en hilos
 * de plataforma.
 */
@AutoConfiguration(
        beforeName = "org.springframework.boot.autoconfigure.task.TaskSchedulingAutoConfiguration",
        afterName = "org.springframework.boot.autoconfigure.kafka.KafkaAutoConfiguration")
public class ConfiguracionDeHilos {

    /**
     * El planificador de {@code @Scheduled}. Con un solo hilo, una tarea lenta frena el relevo del outbox; el tamano
     * sale de {@code spring.task.scheduling.pool.size}.
     */
    @Bean(name = "taskScheduler")
    @ConditionalOnMissingBean(name = "taskScheduler")
    public ThreadPoolTaskScheduler taskScheduler(Environment entorno) {
        ThreadPoolTaskScheduler planificador = new ThreadPoolTaskScheduler();
        planificador.setThreadNamePrefix("programada-");
        planificador.setPoolSize(entorno.getProperty("spring.task.scheduling.pool.size", Integer.class, 4));
        return planificador;
    }

    /** Toda fabrica de oyentes, la de Spring Boot o la que declare un servicio. */
    @Bean
    public static BeanPostProcessor oyentesEnHilosDePlataforma(Environment entorno) {
        return new BeanPostProcessor() {
            @Override
            public Object postProcessAfterInitialization(Object bean, String nombre) {
                if (bean instanceof AbstractKafkaListenerContainerFactory<?, ?, ?> fabrica) {
                    var ejecutor = new SimpleAsyncTaskExecutor("kafka-oyente-");
                    ejecutor.setVirtualThreads(false);
                    fabrica.getContainerProperties().setListenerTaskExecutor(ejecutor);
                    if (entorno.getProperty("spring.kafka.listener.auto-startup", Boolean.class, true)) {
                        fabrica.setAutoStartup(false); // los arranca ConectorDeOyentes
                    }
                }
                return bean;
            }
        };
    }

    @Bean
    @ConditionalOnMissingBean(BrokerDisponible.class)
    public EstadoDelBroker estadoDelBroker(
            ObjectProvider<KafkaAdmin> admin, ObjectProvider<MeterRegistry> metricas, Environment entorno) {
        KafkaAdmin conocido = admin.getIfAvailable();
        return new EstadoDelBroker(
                conocido == null ? () -> true : EstadoDelBroker.sondaDe(conocido.getConfigurationProperties()),
                entorno.getProperty("aportaya.kafka.conexion.espera-maxima", Duration.class, Duration.ofSeconds(30)),
                metricas.getIfAvailable());
    }

    @Bean
    @ConditionalOnMissingBean
    @org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(
            name = "spring.kafka.listener.auto-startup",
            havingValue = "true",
            matchIfMissing = true)
    public ConectorDeOyentes conectorDeOyentes(
            ObjectProvider<KafkaListenerEndpointRegistry> oyentes,
            BrokerDisponible broker,
            ApplicationEventPublisher eventos) {
        return new ConectorDeOyentes(oyentes, broker, eventos);
    }
}
