package bo.aportaya.conversaciones.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.kafka.KafkaAutoConfiguration;
import org.springframework.boot.convert.ApplicationConversionService;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;
import org.springframework.kafka.core.KafkaTemplate;
import org.testcontainers.kafka.KafkaContainer;

/**
 * Condicion 120 con Kafka y PostgreSQL reales: el acceso se abre, se corta en segundos, y una baja que llega con la base caida
 * se aplica sola cuando vuelve. Broker propio: el grupo de consumo es el del servicio y otra prueba podria quedarse el tema.
 */
@Timeout(value = 240, unit = TimeUnit.SECONDS)
class CU155AccesoQueSeQuitaKafkaTest extends BaseDelChat {

    private static final String TEMA = "aportaya.publicidad.miembro_de_socio_actualizado";
    private static final String COLA_MUERTA = TEMA + ConfiguracionMensajeria.SUFIJO_COLA_MUERTA;
    private static final Duration EN_SEGUNDOS = Duration.ofSeconds(5);
    private static KafkaContainer broker;
    private static PasoALaBase paso;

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

    private static AdminClient admin() {
        return AdminClient.create(Map.of("bootstrap.servers", broker.getBootstrapServers()));
    }

    /** El consumidor del servicio, con su base detras del paso que se corta. */
    @Configuration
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
                    Reloj.delSistema());
        }

        @Bean
        LockProvider sinTrabajos() {
            return configuracion -> Optional.empty();
        }
    }

    private void conElServicio(java.util.function.Consumer<KafkaTemplate<Object, Object>> prueba) {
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

    private static void avisar(
            KafkaTemplate<Object, Object> kafka, UUID socio, UUID usuario, boolean activo, int version) {
        kafka.send(
                        TEMA,
                        usuario.toString(),
                        """
                        {"socioId":"%s","usuarioId":"%s","rol":"ATENCION","activo":%s,"version":%d}
                        """
                                .formatted(socio, usuario, activo, version))
                .join();
    }

    private boolean lee(UUID socio, UUID quien) {
        try {
            cu155.bandeja(socio, null, false, 10, null, como(quien));
            return true;
        } catch (ErroresDelChat.NoEncontrado cerrado) {
            return false;
        }
    }

    private static Duration hasta(String que, Duration tope, BooleanSupplier condicion) {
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

    private static long enLaColaMuerta() throws Exception {
        var particion = new TopicPartition(COLA_MUERTA, 0);
        try (var admin = admin()) {
            return admin.listOffsets(Map.of(particion, OffsetSpec.latest()))
                    .partitionResult(particion)
                    .get(30, TimeUnit.SECONDS)
                    .offset();
        }
    }

    @Test
    @DisplayName("cuadre con Kafka real: el alta abre los chats y la baja los cierra en menos de 5 segundos")
    void abreYCierra() {
        UUID socio = socios.socio("Socio de prueba", "https://cdn.ejemplo.invalid/logo.png");
        UUID atiende = usuario();
        conElServicio(kafka -> {
            assertThat(lee(socio, atiende)).isFalse();
            avisar(kafka, socio, atiende, true, 1);
            hasta("que lea (incluye unirse al grupo)", Duration.ofSeconds(60), () -> lee(socio, atiende));
            avisar(kafka, socio, atiende, false, 2);
            Duration tardo = hasta("que deje de leer", EN_SEGUNDOS, () -> !lee(socio, atiende));
            System.out.println("MEDIDO la baja cerro los chats en " + tardo.toMillis() + " ms");
        });
    }

    @Test
    @DisplayName(
            "rechaza perder una baja: con la base caida se reintenta sin tope y en orden, y al volver el acceso se corta solo")
    void conLaBaseCaida() throws Exception {
        UUID socio = socios.socio("Socio de prueba", "https://cdn.ejemplo.invalid/logo.png");
        UUID seVa = usuario();
        UUID entra = usuario();
        long antes = enLaColaMuerta();
        conElServicio(kafka -> {
            avisar(kafka, socio, seVa, true, 1);
            hasta("que lea", Duration.ofSeconds(60), () -> lee(socio, seVa));

            paso.cortar();
            int cortes = paso.rechazados();
            avisar(kafka, socio, seVa, false, 2);
            avisar(kafka, socio, entra, true, 1);
            hasta("mas intentos que el tope comun", Duration.ofSeconds(60), () -> paso.rechazados() >= cortes + 8);
            assertThat(lee(socio, entra))
                    .as("el que venia detras espera su turno")
                    .isFalse();

            paso.volver();
            Duration tardo = hasta("que la baja se aplique sola", EN_SEGUNDOS, () -> !lee(socio, seVa));
            hasta("y despues el que venia detras", EN_SEGUNDOS, () -> lee(socio, entra));
            System.out.println("MEDIDO la base volvio y la baja se aplico en " + tardo.toMillis() + " ms");
        });
        assertThat(enLaColaMuerta()).as("nada se fue a la cola muerta").isEqualTo(antes);
        assertThatThrownBy(() -> cu155.bandeja(socio, null, false, 10, null, como(seVa)))
                .isInstanceOf(ErroresDelChat.NoEncontrado.class);
    }

    @Test
    @DisplayName("rechaza que un aviso ilegible trabe a los que siguen: va a la cola muerta")
    void elIlegibleNoTraba() throws Exception {
        UUID socio = socios.socio("Socio de prueba", "https://cdn.ejemplo.invalid/logo.png");
        UUID atiende = usuario();
        long antes = enLaColaMuerta();
        conElServicio(kafka -> {
            kafka.send(TEMA, "k", "{}").join();
            avisar(kafka, socio, atiende, true, 1);
            hasta("que lea", Duration.ofSeconds(60), () -> lee(socio, atiende));
        });
        assertThat(enLaColaMuerta()).isEqualTo(antes + 1);
    }

    @Test
    @DisplayName("rechaza dejar el acceso si la baja no se pudo aplicar, sin demorar el aviso de otra persona")
    void bajaQueNoSeAplica() throws Exception {
        UUID socio = socios.socio("Socio de prueba", "https://cdn.ejemplo.invalid/logo.png");
        UUID seVa = usuario();
        UUID entra = usuario();
        long antes = enLaColaMuerta();
        conElServicio(kafka -> {
            avisar(kafka, socio, seVa, true, 1);
            hasta("que lea", Duration.ofSeconds(60), () -> lee(socio, seVa));
            var falla = FallaDeEscritura.de("INSERT", seVa);
            try {
                avisar(kafka, socio, seVa, false, 2);
                avisar(kafka, socio, entra, true, 1);
                hasta("que el siguiente se aplique", Duration.ofSeconds(30), () -> lee(socio, entra));
                assertThat(lee(socio, seVa)).isFalse();
            } finally {
                falla.close();
            }
            avisar(kafka, socio, seVa, false, 2); // el reproceso
            avisar(kafka, socio, seVa, true, 3);
            hasta("que un alta posterior vuelva a abrir", EN_SEGUNDOS, () -> lee(socio, seVa));
        });
        assertThat(enLaColaMuerta()).isEqualTo(antes + 1);
    }

    @Test
    @DisplayName("reintento sin tope de la baja que ni siquiera se puede marcar: se aplica sola al arreglarse")
    void bajaQueNoSePuedeMarcar() throws Exception {
        UUID socio = socios.socio("Socio de prueba", "https://cdn.ejemplo.invalid/logo.png");
        UUID seVa = usuario();
        long antes = enLaColaMuerta();
        conElServicio(kafka -> {
            avisar(kafka, socio, seVa, true, 1);
            hasta("que lea", Duration.ofSeconds(60), () -> lee(socio, seVa));
            var falla = FallaDeEscritura.de("INSERT OR UPDATE", seVa);
            try {
                avisar(kafka, socio, seVa, false, 2);
                java.util.concurrent.locks.LockSupport.parkNanos(
                        Duration.ofSeconds(3).toNanos());
            } finally {
                falla.close();
            }
            hasta("que la baja se aplique", Duration.ofSeconds(30), () -> !lee(socio, seVa));
        });
        assertThat(enLaColaMuerta()).isEqualTo(antes);
    }
}
