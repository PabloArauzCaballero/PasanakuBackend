package bo.aportaya.auditoria;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import bo.aportaya.plataforma.pruebas.Espera;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.apache.kafka.clients.admin.Admin;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.serialization.StringSerializer;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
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

    private static String calculado(String periodo, String valor, String unidad) {
        return """
                {"codigo":"%s","nombre":"Por Kafka","valor":"%s","unidad":"%s","periodo":"%s","casos":6,\
                "provisorio":false,"dimension":"GLOBAL","reconstruible":true}"""
                .formatted(CODIGO, valor, unidad, periodo);
    }

    private static void enviar(KafkaProducer<String, String> productor, String topico, String cuerpo, UUID evento)
            throws Exception {
        var mensaje = new ProducerRecord<>(topico, CODIGO, cuerpo);
        mensaje.headers().add("event_id", evento.toString().getBytes(StandardCharsets.UTF_8));
        mensaje.headers().add("correlation_id", UUID.randomUUID().toString().getBytes(StandardCharsets.UTF_8));
        productor.send(mensaje).get();
    }

    private List<String> guardados(String periodo) {
        return base.queryForList(
                "SELECT unidad || ' ' || trim_scale(valor) || ' ' || cantidad_correcciones FROM auditoria.indicador_kpi"
                        + " WHERE codigo = ? AND periodo = ? ORDER BY unidad, cantidad_correcciones",
                String.class,
                CODIGO,
                periodo);
    }

    @Test
    @DisplayName(
            "evento duplicado: el mismo mensaje dos veces deja un valor; lo ilegible no frena; el hueco lleva su motivo")
    void deLaColaALaTabla() throws Exception {
        assertThat(base.queryForObject("SELECT current_user", String.class)).isEqualTo("svc_auditoria");
        base.update(
                """
                INSERT INTO auditoria.definicion_indicador
                  (codigo, version, familia, dueno_familia, sentido_meta, formula, fuente, minimo_casos, vigente_desde)
                VALUES (?, 'v1', 'FINANZAS', 'Tesoreria', 'MAYOR_ES_MEJOR', 'prueba', 'prueba', 5, '2025-01-01')
                """,
                CODIGO);
        Map<String, Object> ajustes =
                Map.of("bootstrap.servers", BaseDePrueba.kafka().getBootstrapServers());
        try (var productor = new KafkaProducer<>(ajustes, new StringSerializer(), new StringSerializer())) {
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
    }
}
