package bo.aportaya.plataforma.mensajeria;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.pruebas.KafkaDePrueba;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import net.javacrumbs.shedlock.core.LockProvider;
import org.apache.kafka.clients.admin.AdminClient;
import org.apache.kafka.clients.admin.AdminClientConfig;
import org.apache.kafka.clients.admin.NewTopic;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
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
import org.testcontainers.kafka.KafkaContainer;

/**
 * R12-01 (REV-12) · con un broker como el de TEST ({@code KAFKA_AUTO_CREATE_TOPICS_ENABLE=false}).
 *
 * <ul>
 *   <li>Con la DLT creada (lo que hace ahora {@code crear-topicos.sh} desde {@code listar_topicos.py}): el mensaje que
 *       falla va a la DLT y el que viene DETRAS se procesa.
 *   <li>Sin la DLT: el oyente de ese topico se detiene (no se pierde nada), pero ya no en silencio: el verificador la
 *       nombra al arrancar y {@code aportaya.kafka.cola_muerta.fallo_publicacion} sube con cada intento. Al crear la DLT
 *       se destraba sola. R12-20: se detiene el OYENTE entero (todos los topicos que escucha), no solo la particion;
 *       por eso aca cada topico tiene su oyente.
 * </ul>
 *
 * <p>Broker propio (no el compartido de {@code BaseDePrueba}, que crea topicos solo). {@code @Timeout(240s)}.
 */
@Timeout(value = 240, unit = TimeUnit.SECONDS)
class ColaMuertaSinAutoCreateKafkaTest {

    private static final String CON_DLT = "prueba.sinauto.condlt." + UUID.randomUUID();
    private static final String SIN_DLT = "prueba.sinauto.sindlt." + UUID.randomUUID();
    static final List<String> PROCESADOS = new CopyOnWriteArrayList<>();
    private static KafkaContainer broker;

    public static String conDlt() {
        return CON_DLT;
    }

    public static String sinDlt() {
        return SIN_DLT;
    }

    /**
     * R12-17 (REV-12): el {@code @Timeout} de la clase NO cubre los metodos de ciclo de vida, y el corredor {@code test}
     * fija {@code junit.jupiter.execution.timeout.default=5s} sin extender {@code beforeall} (solo lo hacen los
     * corredores de integracion, 600 s). Levantar un broker propio tarda mas de 5 s: sin este tope la clase quedaba
     * roja en {@code initializationError} antes de probar nada. Es el presupuesto del ARRANQUE, no el de las pruebas,
     * que siguen con sus 240 s de clase.
     */
    @BeforeAll
    @Timeout(value = 180, unit = TimeUnit.SECONDS)
    static void arrancar() throws Exception {
        broker = new KafkaDePrueba("apache/kafka:3.8.1").withEnv("KAFKA_AUTO_CREATE_TOPICS_ENABLE", "false");
        broker.start();
        // Los topicos de negocio, explicitos como en TEST; la DLT solo para uno de los dos.
        crear(CON_DLT, CON_DLT + ConfiguracionMensajeria.SUFIJO_COLA_MUERTA, SIN_DLT);
    }

    @AfterAll
    static void bajar() {
        if (broker != null) {
            broker.stop();
        }
    }

    private static void crear(String... topicos) throws Exception {
        try (var admin =
                AdminClient.create(Map.of(AdminClientConfig.BOOTSTRAP_SERVERS_CONFIG, broker.getBootstrapServers()))) {
            admin.createTopics(java.util.Arrays.stream(topicos)
                            .map(t -> new NewTopic(t, 1, (short) 1))
                            .toList())
                    .all()
                    .get(30, TimeUnit.SECONDS);
        }
    }

    @Configuration
    static class Escucha {
        @Bean
        LockProvider lockProvider() {
            return configuracion -> Optional.empty();
        }

        @Bean
        io.micrometer.core.instrument.MeterRegistry metricas() {
            return new io.micrometer.core.instrument.simple.SimpleMeterRegistry();
        }

        @Bean
        Oyentes oyentes() {
            return new Oyentes();
        }
    }

    /**
     * R12-18 (REV-12 3.a pasada) · UN oyente (un {@code groupId}, un contenedor, un consumidor) POR topico. Antes los dos
     * topicos compartian un solo {@code @KafkaListener}: cada fallo al publicar en la DLT inexistente hace que
     * {@code DefaultErrorHandler} re-busque TODAS las particiones del lote, y si el lote traia primero al topico SIN DLT,
     * {@code bueno-1} del topico CON DLT no se procesaba nunca (rojo intermitente, segun el orden de las particiones).
     * Lo que esta prueba afirma es lo que pasa en UNA cola; mezclar dos colas en un consumidor es el riesgo R12-20, que
     * en produccion mitigan {@code crear-topicos.sh} y {@link VerificadorDeColasMuertas}.
     */
    static class Oyentes {
        @KafkaListener(
                topics = "#{T(bo.aportaya.plataforma.mensajeria.ColaMuertaSinAutoCreateKafkaTest).conDlt()}",
                groupId = "sin-auto-create-con-dlt")
        void conDlt(org.apache.kafka.clients.consumer.ConsumerRecord<String, String> r) {
            procesar(r);
        }

        @KafkaListener(
                topics = "#{T(bo.aportaya.plataforma.mensajeria.ColaMuertaSinAutoCreateKafkaTest).sinDlt()}",
                groupId = "sin-auto-create-sin-dlt")
        void sinDlt(org.apache.kafka.clients.consumer.ConsumerRecord<String, String> r) {
            procesar(r);
        }

        private static void procesar(org.apache.kafka.clients.consumer.ConsumerRecord<String, String> r) {
            if (r.value().startsWith("malo")) {
                throw new IllegalArgumentException("ilegible");
            }
            PROCESADOS.add(r.topic() + "|" + r.value());
        }
    }

    private static void esperarHasta(String que, BooleanSupplier condicion) throws InterruptedException {
        long hasta = System.nanoTime() + Duration.ofSeconds(120).toNanos();
        while (!condicion.getAsBoolean()) {
            assertThat(System.nanoTime()).as("esperando: %s", que).isLessThan(hasta);
            TimeUnit.MILLISECONDS.sleep(200);
        }
    }

    @Test
    @DisplayName(
            "R12-01: sin auto-create · con la DLT creada el de atras se procesa; sin ella la traba es VISIBLE (verificador + metrica) y se destraba al crearla")
    void sinAutoCreate() {
        new ApplicationContextRunner()
                .withInitializer(
                        c -> c.getBeanFactory().setConversionService(ApplicationConversionService.getSharedInstance()))
                .withConfiguration(AutoConfigurations.of(KafkaAutoConfiguration.class, ConfiguracionMensajeria.class))
                .withUserConfiguration(Escucha.class)
                .withPropertyValues(
                        "spring.kafka.bootstrap-servers=" + broker.getBootstrapServers(),
                        "spring.kafka.consumer.auto-offset-reset=earliest",
                        // Que un envio a un topico inexistente falle en 3 s y no en 60 (el default del productor).
                        "spring.kafka.producer.properties.max.block.ms=3000",
                        "aportaya.esquema=prueba",
                        "aportaya.outbox.habilitado=false")
                .run(ctx -> {
                    assertThat(ctx).hasNotFailed();
                    var metricas = ctx.getBean(io.micrometer.core.instrument.MeterRegistry.class);
                    // Al arrancar, el verificador nombra la DLT que falta (y solo esa).
                    assertThat(ctx.getBean(VerificadorDeColasMuertas.class).verificar())
                            .isEqualTo(Set.of(SIN_DLT + ConfiguracionMensajeria.SUFIJO_COLA_MUERTA));
                    @SuppressWarnings("unchecked")
                    KafkaTemplate<Object, Object> plantilla = ctx.getBean(KafkaTemplate.class);
                    for (String t : List.of(CON_DLT, SIN_DLT)) {
                        plantilla.send(t, "k", "malo-1").get(30, TimeUnit.SECONDS);
                        plantilla.send(t, "k", "bueno-1").get(30, TimeUnit.SECONDS);
                    }

                    // Con DLT: el malo va a la cola muerta y el de atras se procesa.
                    esperarHasta("bueno-1 de " + CON_DLT, () -> PROCESADOS.contains(CON_DLT + "|bueno-1"));
                    assertThat(ColaMuertaKafkaTestLector.leer(broker.getBootstrapServers(), CON_DLT))
                            .containsExactly("malo-1");

                    // Sin DLT: su oyente queda detenido, pero se VE: el contador de fallos de publicacion sube.
                    esperarHasta("dos fallos de publicacion en la DLT de " + SIN_DLT, () -> {
                        var c = metricas.find(AvisoDeColaMuerta.METRICA_FALLO)
                                .tag("topico", SIN_DLT)
                                .counter();
                        return c != null && c.count() >= 2;
                    });
                    assertThat(PROCESADOS).doesNotContain(SIN_DLT + "|bueno-1");

                    // Se crea la DLT que faltaba (lo que hace crear-topicos.sh): se destraba sola, sin perder nada.
                    crear(SIN_DLT + ConfiguracionMensajeria.SUFIJO_COLA_MUERTA);
                    esperarHasta("bueno-1 de " + SIN_DLT, () -> PROCESADOS.contains(SIN_DLT + "|bueno-1"));
                    assertThat(ColaMuertaKafkaTestLector.leer(broker.getBootstrapServers(), SIN_DLT))
                            .containsExactly("malo-1");
                    assertThat(ctx.getBean(VerificadorDeColasMuertas.class).verificar())
                            .isEmpty();
                });
    }
}
