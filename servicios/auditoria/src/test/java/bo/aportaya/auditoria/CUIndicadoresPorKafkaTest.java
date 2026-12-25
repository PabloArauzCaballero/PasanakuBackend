package bo.aportaya.auditoria;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import bo.aportaya.plataforma.pruebas.Espera;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.apache.kafka.clients.admin.Admin;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.serialization.StringSerializer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.config.KafkaListenerEndpointRegistry;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * Tableros · el camino de un indicador con un broker REAL, el servicio entero levantado y el rol {@code svc_auditoria}: lo que
 * el dueño publica queda guardado, un mensaje repetido no duplica y lo ilegible no frena lo que viene detras.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class CUIndicadoresPorKafkaTest {

    private static final String CALCULADO = "aportaya.nucleo_financiero.indicador_calculado";
    private static final String SIN_VALOR = "aportaya.nucleo_financiero.indicador_sin_valor";
    private static final String CODIGO = "T_KAFKA_46";

    @DynamicPropertySource
    static void configuracion(DynamicPropertyRegistry registro) throws Exception {
        var base = BaseDePrueba.contenedor();
        var kafka = BaseDePrueba.kafka();
        // Los oyentes se suscriben por patron: los topicos tienen que existir antes, como los crea el despliegue.
        try (var admin = Admin.create(Map.of("bootstrap.servers", (Object) kafka.getBootstrapServers()))) {
            admin.createTopics(List.of(
                            new NewTopic(CALCULADO, 1, (short) 1),
                            new NewTopic(CALCULADO + ".DLT", 1, (short) 1),
                            new NewTopic(SIN_VALOR, 1, (short) 1),
                            new NewTopic(SIN_VALOR + ".DLT", 1, (short) 1)))
                    .all()
                    .get();
        }
        registro.add("spring.datasource.url", base::getJdbcUrl);
        registro.add("spring.datasource.username", base::getUsername);
        registro.add("spring.datasource.password", base::getPassword);
        registro.add("spring.datasource.hikari.connection-init-sql", () -> "SET ROLE svc_auditoria");
        registro.add("spring.kafka.bootstrap-servers", kafka::getBootstrapServers);
        registro.add("spring.kafka.consumer.auto-offset-reset", () -> "earliest");
        registro.add("aportaya.jwt.jwks-uri", () -> "http://identidad:8080/.well-known/jwks.json");
        registro.add("SEGURIDAD_PIMIENTA", () -> "pimienta-de-prueba");
    }

    @Autowired
    private JdbcTemplate base;

    @Autowired
    private KafkaListenerEndpointRegistry oyentes;

    @BeforeEach
    void definicion() {
        base.update(
                """
                INSERT INTO auditoria.definicion_indicador
                  (codigo, version, familia, dueno_familia, sentido_meta, formula, fuente, minimo_casos, vigente_desde)
                VALUES (?, 'v1', 'FINANZAS', 'Tesoreria', 'MAYOR_ES_MEJOR', 'prueba', 'prueba', 5, '2025-01-01')
                ON CONFLICT DO NOTHING
                """,
                CODIGO);
    }

    private static KafkaProducer<String, String> productor() {
        Map<String, Object> ajustes =
                Map.of("bootstrap.servers", BaseDePrueba.kafka().getBootstrapServers());
        return new KafkaProducer<>(ajustes, new StringSerializer(), new StringSerializer());
    }

    private static String calculado(String periodo, String valor, String unidad) {
        return """
                {"codigo":"%s","nombre":"Por Kafka","valor":"%s","unidad":"%s","periodo":"%s","casos":6,\
                "provisorio":false,"dimension":"GLOBAL","reconstruible":true,"personas":6,"margen":"90.00"}"""
                .formatted(CODIGO, valor, unidad, periodo);
    }

    private static void enviar(KafkaProducer<String, String> productor, String topico, String cuerpo, UUID evento)
            throws Exception {
        enviar(productor, topico, cuerpo, evento, Instant.now());
    }

    private static void enviar(
            KafkaProducer<String, String> productor, String topico, String cuerpo, UUID evento, Instant calculado)
            throws Exception {
        var mensaje = new ProducerRecord<>(topico, CODIGO, cuerpo);
        mensaje.headers().add("event_id", evento.toString().getBytes(StandardCharsets.UTF_8));
        mensaje.headers().add("correlation_id", UUID.randomUUID().toString().getBytes(StandardCharsets.UTF_8));
        mensaje.headers().add("occurred_at", calculado.toString().getBytes(StandardCharsets.UTF_8));
        productor.send(mensaje).get();
    }

    private List<String> guardados(String periodo) {
        return base.queryForList(
                """
                SELECT unidad || ' ' || trim_scale(valor) || ' ' || cantidad_correcciones FROM auditoria.indicador_kpi
                 WHERE codigo = ? AND periodo = ? ORDER BY unidad, cantidad_correcciones
                """,
                String.class,
                CODIGO,
                periodo);
    }

    private List<String> publicados() {
        return base.queryForList(
                "SELECT periodo FROM auditoria.indicador_publicado WHERE codigo = ?", String.class, CODIGO);
    }

    @Test
    @DisplayName(
            "evento duplicado: el mismo mensaje dos veces deja un valor; lo ilegible no frena; el hueco lleva su motivo")
    void deLaColaALaTabla() throws Exception {
        assertThat(base.queryForObject("SELECT current_user", String.class)).isEqualTo("svc_auditoria");
        try (var productor = productor()) {
            UUID repetido = UUID.randomUUID();
            enviar(productor, CALCULADO, calculado("2046-01-01", "10.00", "BOB"), repetido);
            enviar(productor, CALCULADO, calculado("2046-01-01", "10.00", "BOB"), repetido);
            enviar(productor, CALCULADO, "esto no es un indicador", UUID.randomUUID());
            enviar(productor, CALCULADO, calculado("2046-01-01", "3.00", "USD"), UUID.randomUUID());
            enviar(productor, CALCULADO, calculado("2046-01-01", "8.00", "BOB"), UUID.randomUUID());
            enviar(
                    productor,
                    SIN_VALOR,
                    "{\"codigo\":\"%s\",\"periodo\":\"2046-01-02\",\"motivo\":\"SIN_DATOS\"}".formatted(CODIGO),
                    UUID.randomUUID());
        }

        Espera.hasta(
                Duration.ofSeconds(60),
                Duration.ofMillis(200),
                "los indicadores llegan a la tabla",
                () -> guardados("2046-01-01").size() == 3
                        && !base.queryForList(
                                        "SELECT motivo FROM auditoria.indicador_sin_valor WHERE codigo = ?", CODIGO)
                                .isEmpty());

        assertThat(guardados("2046-01-01")).containsExactly("BOB 10 0", "BOB 8 1", "USD 3 0");
        assertThat(guardados("2046-01-02")).isEmpty();
        // El dia no se publica a las areas, aunque tenga seis personas. El mes, si.
        assertThat(publicados()).isEmpty();
        try (var productor = productor()) {
            enviar(
                    productor,
                    CALCULADO,
                    calculado("2026-05", "80.00", "BOB"),
                    UUID.randomUUID(),
                    Instant.parse("2026-06-07T06:15:00Z"));
            enviar(productor, CALCULADO, calculado("2026-12-01", "1.00", "BOB"), UUID.randomUUID());
        }
        Espera.hasta(Duration.ofSeconds(60), Duration.ofMillis(200), "el mes cerrado se publica", () -> !publicados()
                .isEmpty());
        assertThat(publicados()).containsExactly("2026-05");
    }

    @Test
    @DisplayName("caída: lo publicado mientras nadie escucha se guarda al volver, una sola vez")
    void consumidorCaido() throws Exception {
        oyentes.stop();
        assertThat(oyentes.getListenerContainers()).noneMatch(c -> c.isRunning());
        try (var productor = productor()) {
            UUID evento = UUID.randomUUID();
            enviar(productor, CALCULADO, calculado("2046-02-01", "7.00", "BOB"), evento);
            enviar(productor, CALCULADO, calculado("2046-02-01", "7.00", "BOB"), evento);
            enviar(productor, CALCULADO, calculado("2046-02-02", "9.00", "BOB"), UUID.randomUUID());
        }
        assertThat(guardados("2046-02-01")).isEmpty();

        oyentes.start();

        // El segundo dia viaja detras de los dos repetidos: cuando esta, los tres ya se procesaron.
        Espera.hasta(Duration.ofSeconds(60), Duration.ofMillis(200), "lo pendiente llega a la tabla", () -> !guardados(
                        "2046-02-02")
                .isEmpty());
        assertThat(guardados("2046-02-01")).containsExactly("BOB 7 0");
    }
}
