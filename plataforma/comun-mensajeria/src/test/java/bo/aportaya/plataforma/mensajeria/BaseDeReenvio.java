package bo.aportaya.plataforma.mensajeria;

import bo.aportaya.plataforma.mensajeria.ReenvioDeAtrasados.Pedido;
import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import bo.aportaya.plataforma.pruebas.KafkaDePrueba;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.apache.kafka.clients.admin.AdminClient;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.Table;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaTemplate;

/**
 * El armado de las pruebas de {@link ReenvioDeAtrasados}. Volver a mandar al mayor lo que Kafka ya no guarda. Base y broker reales; el broker es propio y revisa la retencion cada
 * medio segundo, para que el mensaje original venza DE VERDAD y no por un borrado de la prueba.
 */
abstract class BaseDeReenvio {

    protected static final String ESQUEMA = "tarifas";
    protected static final String TIPO = "tarifas.comision_devengada";
    protected static final String REVERSA = "tarifas.comision_devuelta";
    protected static final String TEMA = "aportaya." + TIPO;
    protected static final String MOTIVO = "el consumo estuvo apagado diez dias";
    protected static final Table<?> EVENTOS = DSL.table(DSL.name(ESQUEMA, "evento_dominio"));
    protected static final Table<?> CORRIDAS = DSL.table(DSL.name(ESQUEMA, "corrida_de_atrasados"));

    private static KafkaDePrueba broker;
    protected static DSLContext dsl;
    protected static KafkaTemplate<String, String> kafka;
    private static DefaultKafkaProducerFactory<String, String> fabrica;

    protected final OffsetDateTime desde = OffsetDateTime.parse("2026-11-01T00:00:00Z");
    protected final Pedido pedido = new Pedido(Set.of(TIPO, REVERSA), desde, desde.plusDays(1));

    @BeforeAll
    static void levantar() throws Exception {
        broker = new KafkaDePrueba(BaseDePrueba.kafka().getDockerImageName());
        broker.withEnv("KAFKA_LOG_RETENTION_CHECK_INTERVAL_MS", "500");
        broker.withEnv("KAFKA_LOG_INITIAL_TASK_DELAY_MS", "500");
        broker.start();
        fabrica = new DefaultKafkaProducerFactory<>(
                Map.of("bootstrap.servers", broker.getBootstrapServers()),
                new StringSerializer(),
                new StringSerializer());
        kafka = new KafkaTemplate<>(fabrica);
        try (var admin = AdminClient.create(Map.of("bootstrap.servers", broker.getBootstrapServers()))) {
            admin.createTopics(List.of(new NewTopic(TEMA, 1, (short) 1)
                            .configs(Map.of("retention.ms", "1000", "file.delete.delay.ms", "100"))))
                    .all()
                    .get(30, TimeUnit.SECONDS);
        }
        var base = BaseDePrueba.contenedor();
        dsl = DSL.using(
                new DriverManagerDataSource(base.getJdbcUrl(), base.getUsername(), base.getPassword()),
                SQLDialect.POSTGRES);
    }

    @AfterAll
    static void bajar() {
        fabrica.destroy();
        broker.stop();
    }

    @BeforeEach
    @AfterEach
    void limpiar() {
        dsl.deleteFrom(CORRIDAS).execute();
        dsl.deleteFrom(EVENTOS).execute();
    }

    protected UUID publicado(String tipo, int minuto) {
        UUID id = UUID.randomUUID();
        dsl.execute(
                """
                INSERT INTO {0} (id, tipo, agregado, agregado_id, payload, metadatos, correlation_id, causation_id,
                                 ocurrido_en, estado, publicado_en)
                VALUES ({1}, {2}, 'devengo', gen_random_uuid(), jsonb_build_object('n', {3}), '{}', gen_random_uuid(),
                        gen_random_uuid(), {4}, 'PUBLICADO', now())
                """,
                EVENTOS, DSL.val(id), DSL.val(tipo), DSL.val(minuto), DSL.val(desde.plusMinutes(minuto)));
        return id;
    }

    protected ReenvioDeAtrasados reenvio(KafkaTemplate<String, String> plantilla) {
        return new ReenvioDeAtrasados(ESQUEMA, dsl, plantilla, Set.of(TIPO, REVERSA), Duration.ofSeconds(20));
    }

    /** Todo lo que hay ahora en un tema, de principio a fin. */
    protected static List<ConsumerRecord<String, String>> leer(String tema) {
        List<ConsumerRecord<String, String>> leidos = new ArrayList<>();
        try (var lector = new KafkaConsumer<>(
                Map.<String, Object>of("bootstrap.servers", broker.getBootstrapServers()),
                new StringDeserializer(),
                new StringDeserializer())) {
            var particion = new TopicPartition(tema, 0);
            lector.assign(List.of(particion));
            lector.seekToBeginning(List.of(particion));
            long fin = lector.endOffsets(List.of(particion)).get(particion);
            while (lector.position(particion) < fin) {
                lector.poll(Duration.ofMillis(200)).forEach(leidos::add);
            }
        }
        return leidos;
    }

    protected static Map<String, String> cabeceras(ConsumerRecord<String, String> r) {
        Map<String, String> h = new HashMap<>();
        r.headers().forEach(c -> h.put(c.key(), new String(c.value(), StandardCharsets.UTF_8)));
        return h;
    }

    /** Los {@code event_id} que hay en el tema de atrasados, sin contar lo que dejaron las otras pruebas. */
    protected static List<UUID> reenviados(String tipo, List<UUID> deEstaPrueba) {
        return leer("aportaya." + tipo + ReenvioDeAtrasados.SUFIJO).stream()
                .map(r -> UUID.fromString(cabeceras(r).get("event_id")))
                .filter(deEstaPrueba::contains)
                .toList();
    }

    protected static void crearTema(String tipo) {
        try (var admin = AdminClient.create(Map.of("bootstrap.servers", broker.getBootstrapServers()))) {
            String tema = "aportaya." + tipo + ReenvioDeAtrasados.SUFIJO;
            if (!admin.listTopics().names().get(30, TimeUnit.SECONDS).contains(tema)) {
                admin.createTopics(List.of(new NewTopic(tema, 1, (short) 1)))
                        .all()
                        .get(30, TimeUnit.SECONDS);
            }
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
