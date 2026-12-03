package bo.aportaya.plataforma.mensajeria;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import net.javacrumbs.shedlock.core.LockProvider;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.header.Header;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.kafka.KafkaAutoConfiguration;
import org.springframework.boot.convert.ApplicationConversionService;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.core.KafkaTemplate;

/**
 * B-13 · un mensaje que el consumidor no puede procesar termina en {@code <topico>.DLT}, no descartado.
 *
 * <p>Contexto armado como en cualquier servicio (auto-configuracion de Kafka + {@link ConfiguracionMensajeria}) contra
 * un broker real. Las esperas se achican por propiedad para que la prueba no dure un minuto; el tope y la forma
 * (exponencial, con techo) son los mismos de produccion.
 *
 * <p>{@code @Timeout(180s)}: broker real y dos uniones a grupo de consumo.
 */
@Timeout(value = 180, unit = TimeUnit.SECONDS)
class ColaMuertaKafkaTest {

    private static final String SIEMPRE_FALLA = "prueba.dlt.falla." + UUID.randomUUID();
    private static final String ILEGIBLE = "prueba.dlt.ilegible." + UUID.randomUUID();
    static final Map<String, AtomicInteger> INTENTOS = new ConcurrentHashMap<>();

    public static String siempreFalla() {
        return SIEMPRE_FALLA;
    }

    public static String ilegible() {
        return ILEGIBLE;
    }

    @Configuration
    static class Escucha {
        @Bean
        LockProvider lockProvider() {
            return configuracion -> Optional.empty();
        }

        @Bean
        Oyentes oyentes() {
            return new Oyentes();
        }

        @Bean
        io.micrometer.core.instrument.MeterRegistry metricas() {
            return new io.micrometer.core.instrument.simple.SimpleMeterRegistry();
        }
    }

    static class Oyentes {
        @KafkaListener(
                topics = "#{T(bo.aportaya.plataforma.mensajeria.ColaMuertaKafkaTest).siempreFalla()}",
                groupId = "dlt-falla")
        void falla(String valor) {
            INTENTOS.computeIfAbsent(SIEMPRE_FALLA, k -> new AtomicInteger()).incrementAndGet();
            throw new IllegalStateException("la dependencia no responde");
        }

        @KafkaListener(
                topics = "#{T(bo.aportaya.plataforma.mensajeria.ColaMuertaKafkaTest).ilegible()}",
                groupId = "dlt-ilegible")
        void rechaza(String valor) {
            rechazar(valor);
        }

        private void rechazar(String valor) {
            INTENTOS.computeIfAbsent(ILEGIBLE, k -> new AtomicInteger()).incrementAndGet();
            throw new IllegalArgumentException("El evento no trae monto");
        }
    }

    static ApplicationContextRunner contexto() {
        return new ApplicationContextRunner()
                // Lo que tiene cada servicio real (SpringApplication): sin esto, @Value Duration no se convierte.
                .withInitializer(
                        c -> c.getBeanFactory().setConversionService(ApplicationConversionService.getSharedInstance()))
                .withConfiguration(AutoConfigurations.of(KafkaAutoConfiguration.class, ConfiguracionMensajeria.class))
                .withUserConfiguration(Escucha.class)
                .withPropertyValues(
                        "spring.kafka.bootstrap-servers=" + BaseDePrueba.kafka().getBootstrapServers(),
                        "spring.kafka.consumer.auto-offset-reset=earliest",
                        "aportaya.esquema=prueba",
                        "aportaya.outbox.habilitado=false",
                        "aportaya.kafka.reintentos.maximo=2",
                        "aportaya.kafka.reintentos.espera-inicial=PT0.2S",
                        "aportaya.kafka.reintentos.espera-maxima=PT0.4S",
                        "aportaya.kafka.reproceso.tope=3");
    }

    static void publicar(KafkaTemplate<Object, Object> plantilla, String topico, String traza) throws Exception {
        var registro = new ProducerRecord<Object, Object>(topico, "agregado-1", "{\"pagoId\":\"x\"}");
        registro.headers().add("trace_id", traza.getBytes(StandardCharsets.UTF_8));
        registro.headers().add("event_id", UUID.randomUUID().toString().getBytes(StandardCharsets.UTF_8));
        plantilla.send(registro).get(30, TimeUnit.SECONDS);
    }

    /** Lee la DLT con un consumidor aparte, real; espera hasta encontrar un mensaje o vencer. */
    static List<ConsumerRecord<String, String>> leerColaMuerta(String topico) {
        var propiedades = Map.<String, Object>of(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG,
                BaseDePrueba.kafka().getBootstrapServers(),
                ConsumerConfig.GROUP_ID_CONFIG,
                "lector-" + UUID.randomUUID(),
                ConsumerConfig.AUTO_OFFSET_RESET_CONFIG,
                "earliest",
                ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG,
                StringDeserializer.class,
                ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG,
                StringDeserializer.class);
        List<ConsumerRecord<String, String>> leidos = new ArrayList<>();
        try (var consumidor = new KafkaConsumer<String, String>(propiedades)) {
            consumidor.subscribe(List.of(topico + ConfiguracionMensajeria.SUFIJO_COLA_MUERTA));
            long hasta = System.nanoTime() + Duration.ofSeconds(90).toNanos();
            while (leidos.isEmpty() && System.nanoTime() < hasta) {
                consumidor.poll(Duration.ofMillis(500)).forEach(leidos::add);
            }
        }
        return leidos;
    }

    private static String cabecera(ConsumerRecord<String, String> registro, String nombre) {
        Header h = registro.headers().lastHeader(nombre);
        return h == null ? null : new String(h.value(), StandardCharsets.UTF_8);
    }

    @Test
    @DisplayName(
            "B-13: Dado un consumidor que falla siempre · Cuando se agotan los reintentos con tope · Entonces el mensaje llega a <topico>.DLT con su trace_id")
    void elMensajeFallidoLlegaALaColaMuerta() {
        contexto().run(ctx -> {
            assertThat(ctx).hasNotFailed();
            @SuppressWarnings("unchecked")
            KafkaTemplate<Object, Object> plantilla = ctx.getBean(KafkaTemplate.class);
            String traza = UUID.randomUUID().toString();
            publicar(plantilla, SIEMPRE_FALLA, traza);

            var muertos = leerColaMuerta(SIEMPRE_FALLA);

            assertThat(muertos).hasSize(1);
            assertThat(muertos.get(0).value()).isEqualTo("{\"pagoId\":\"x\"}");
            assertThat(muertos.get(0).key()).isEqualTo("agregado-1");
            assertThat(cabecera(muertos.get(0), "trace_id")).isEqualTo(traza);
            assertThat(cabecera(muertos.get(0), "kafka_dlt-original-topic")).isEqualTo(SIEMPRE_FALLA);
            // 1 intento + 2 reintentos (el tope configurado), ni uno mas.
            assertThat(INTENTOS.get(SIEMPRE_FALLA).get()).isEqualTo(3);
        });
    }

    @Test
    @DisplayName(
            "B-13: Dado un mensaje ilegible (IllegalArgumentException) · Cuando el consumidor lo rechaza · Entonces va a la DLT sin reintentos")
    void loIlegibleNoSeReintenta() {
        contexto().run(ctx -> {
            assertThat(ctx).hasNotFailed();
            @SuppressWarnings("unchecked")
            KafkaTemplate<Object, Object> plantilla = ctx.getBean(KafkaTemplate.class);
            publicar(plantilla, ILEGIBLE, UUID.randomUUID().toString());

            var muertos = leerColaMuerta(ILEGIBLE);

            assertThat(muertos).hasSize(1);
            assertThat(INTENTOS.get(ILEGIBLE).get()).isEqualTo(1);
        });
    }
}
