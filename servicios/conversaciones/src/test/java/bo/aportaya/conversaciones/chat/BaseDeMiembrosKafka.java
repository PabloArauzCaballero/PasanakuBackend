package bo.aportaya.conversaciones.chat;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.conversaciones.dominio.chat.ErroresDelChat;
import bo.aportaya.conversaciones.infraestructura.chat.ConsumidorDeMiembrosKafka;
import bo.aportaya.conversaciones.infraestructura.chat.MiembrosDelSocioPorReplica;
import bo.aportaya.conversaciones.infraestructura.chat.ReintentoDeMiembros;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.ConfiguracionMensajeria;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import bo.aportaya.plataforma.pruebas.KafkaDePrueba;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import net.javacrumbs.shedlock.core.LockProvider;
import org.apache.kafka.clients.admin.AdminClient;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.admin.OffsetSpec;
import org.apache.kafka.common.TopicPartition;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Timeout;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.kafka.KafkaAutoConfiguration;
import org.springframework.boot.convert.ApplicationConversionService;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;
import org.springframework.kafka.core.KafkaTemplate;
import org.testcontainers.kafka.KafkaContainer;

/** Kafka y PostgreSQL reales para el consumidor de quien atiende un negocio. Broker propio por clase. */
@Timeout(value = 240, unit = TimeUnit.SECONDS)
abstract class BaseDeMiembrosKafka extends BaseDelChat {

    static final String TEMA = "aportaya.publicidad.miembro_de_socio_actualizado";
    static final String COLA_MUERTA = TEMA + ConfiguracionMensajeria.SUFIJO_COLA_MUERTA;
    static final Duration EN_SEGUNDOS = Duration.ofSeconds(5);
    static KafkaContainer broker;
    static PasoALaBase paso;

    @BeforeAll
    @Timeout(value = 180, unit = TimeUnit.SECONDS)
    static void arrancar() throws Exception {
        paso = new PasoALaBase(((DriverManagerDataSource) ComoElServicio.dueno()).getUrl());
        broker = new KafkaDePrueba("apache/kafka:3.8.1").withEnv("KAFKA_AUTO_CREATE_TOPICS_ENABLE", "false");
        broker.start();
        try (var admin = admin()) {
            admin.createTopics(List.of(new NewTopic(TEMA, 1, (short) 1), new NewTopic(COLA_MUERTA, 1, (short) 1)))
                    .all()
                    .get(30, TimeUnit.SECONDS);
        }
    }

    /** Si una prueba falla con la base cortada, la siguiente no hereda el corte. */
    @BeforeEach
    void conLaBaseArriba() {
        paso.volver();
    }

    @AfterAll
    static void bajar() throws Exception {
        broker.stop();
        paso.close();
    }

    static AdminClient admin() {
        return AdminClient.create(Map.of("bootstrap.servers", broker.getBootstrapServers()));
    }

    /** El consumidor del servicio, con su base detras del paso que se corta. De prueba: que no lo levante el escaneo. */
    @TestConfiguration
    @Import(ReintentoDeMiembros.class)
    static class Servicio {
        @Bean
        ConsumidorDeMiembrosKafka consumidor() {
            var fuente = (DriverManagerDataSource) ComoElServicio.conRol("svc_conversaciones");
            fuente.setUrl(paso.url(fuente.getUrl()));
            return new ConsumidorDeMiembrosKafka(
                    new MiembrosDelSocioPorReplica(
                            DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES),
                            new DataSourceTransactionManager(fuente)),
                    Reloj.delSistema(),
                    new io.micrometer.core.instrument.simple.SimpleMeterRegistry());
        }

        @Bean
        LockProvider sinTrabajos() {
            return configuracion -> Optional.empty();
        }
    }

    void conElServicio(java.util.function.Consumer<KafkaTemplate<Object, Object>> prueba) {
        new ApplicationContextRunner()
                .withInitializer(
                        c -> c.getBeanFactory().setConversionService(ApplicationConversionService.getSharedInstance()))
                .withConfiguration(AutoConfigurations.of(KafkaAutoConfiguration.class, ConfiguracionMensajeria.class))
                .withUserConfiguration(Servicio.class)
                .withPropertyValues(
                        "spring.kafka.bootstrap-servers=" + broker.getBootstrapServers(),
                        "aportaya.esquema=conversaciones",
                        "aportaya.outbox.habilitado=false",
                        // El tope comun, corto: sin el reintento propio, la baja iria a la cola muerta al tercer
                        // intento.
                        "aportaya.kafka.reintentos.maximo=2",
                        "aportaya.kafka.reintentos.espera-inicial=PT0.1S",
                        "aportaya.chat.miembros-reintento-ms=300")
                .run(ctx -> {
                    assertThat(ctx).hasNotFailed();
                    @SuppressWarnings("unchecked")
                    KafkaTemplate<Object, Object> kafka = ctx.getBean(KafkaTemplate.class);
                    prueba.accept(kafka);
                });
    }

    static void avisar(KafkaTemplate<Object, Object> kafka, UUID socio, UUID usuario, boolean activo, int version) {
        avisar(kafka, socio, usuario, "ATENCION", activo, version);
    }

    static void avisar(
            KafkaTemplate<Object, Object> kafka, UUID socio, UUID usuario, String rol, boolean activo, int version) {
        kafka.send(
                        TEMA,
                        usuario.toString(),
                        """
                        {"socioId":"%s","usuarioId":"%s","rol":"%s","activo":%s,"version":%d}
                        """
                                .formatted(socio, usuario, rol, activo, version))
                .join();
    }

    boolean lee(UUID socio, UUID quien) {
        try {
            cu155.bandeja(socio, null, false, 10, null, como(quien));
            return true;
        } catch (ErroresDelChat.NoEncontrado cerrado) {
            return false;
        }
    }

    static Duration hasta(String que, Duration tope, BooleanSupplier condicion) {
        long desde = System.nanoTime();
        while (!condicion.getAsBoolean()) {
            assertThat(Duration.ofNanos(System.nanoTime() - desde))
                    .as("esperando: %s", que)
                    .isLessThan(tope);
            java.util.concurrent.locks.LockSupport.parkNanos(
                    Duration.ofMillis(50).toNanos());
        }
        return Duration.ofNanos(System.nanoTime() - desde);
    }

    static long enLaColaMuerta() throws Exception {
        var particion = new TopicPartition(COLA_MUERTA, 0);
        try (var admin = admin()) {
            return admin.listOffsets(Map.of(particion, OffsetSpec.latest()))
                    .partitionResult(particion)
                    .get(30, TimeUnit.SECONDS)
                    .offset();
        }
    }
}
