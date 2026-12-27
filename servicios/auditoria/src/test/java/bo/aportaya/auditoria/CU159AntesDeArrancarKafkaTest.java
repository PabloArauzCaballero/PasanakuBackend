package bo.aportaya.auditoria;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.serialization.StringSerializer;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * CU-159 · Un hecho grave publicado antes de que {@code auditoria} escuche por primera vez no se pierde (R3 en #1092). Una
 * discrepancia con el proveedor se avisa una sola vez: si ese aviso se saltea, el incidente no se abre nunca.
 *
 * <p>El proceso real, con Kafka y PostgreSQL. {@code auto-offset-reset} NO se fuerza aca: vale el de {@code application.yml}.
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "spring.application.name=auditoria-primer-arranque")
@DirtiesContext
class CU159AntesDeArrancarKafkaTest {

    private static final UUID ORDEN = UUID.randomUUID();

    @DynamicPropertySource
    static void configuracion(DynamicPropertyRegistry registro) {
        var contenedor = BaseDePrueba.contenedor();
        registro.add("spring.datasource.url", contenedor::getJdbcUrl);
        registro.add("spring.datasource.username", contenedor::getUsername);
        registro.add("spring.datasource.password", contenedor::getPassword);
        registro.add(
                "spring.kafka.bootstrap-servers", () -> BaseDePrueba.kafka().getBootstrapServers());
        registro.add("aportaya.jwt.jwks-uri", () -> "http://identidad:8080/.well-known/jwks.json");
        registro.add("SEGURIDAD_PIMIENTA", () -> "pimienta-de-prueba");
    }

    /** Antes de que exista el contexto: el grupo de consumo todavia no tiene posicion guardada. */
    @BeforeAll
    static void loPublicaNucleoConAuditoriaSinArrancar() throws Exception {
        var mensaje = new ProducerRecord<>(
                "aportaya.nucleo_financiero.discrepancia_detectada", ORDEN.toString(), "{\"tipo\":\"MONTO_DISTINTO\"}");
        Map.of(
                        "event_id", UUID.randomUUID().toString(),
                        "correlation_id", UUID.randomUUID().toString(),
                        "type", "nucleo_financiero.discrepancia_detectada")
                .forEach((k, v) -> mensaje.headers().add(k, v.getBytes(StandardCharsets.UTF_8)));
        try (var productor = new KafkaProducer<String, String>(Map.of(
                ProducerConfig.BOOTSTRAP_SERVERS_CONFIG,
                BaseDePrueba.kafka().getBootstrapServers(),
                ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG,
                StringSerializer.class,
                ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG,
                StringSerializer.class))) {
            productor.send(mensaje).get();
        }
    }

    @Test
    @DisplayName("rechaza perder lo publicado antes del primer arranque: el incidente se abre igual")
    void abreElIncidente() throws Exception {
        Instant limite = Instant.now().plus(Duration.ofSeconds(60));
        while (incidentes() == 0 && Instant.now().isBefore(limite)) {
            Thread.sleep(200);
        }
        assertThat(incidentes()).isEqualTo(1);
    }

    private static int incidentes() throws Exception {
        try (var c = BaseDePrueba.contenedor().createConnection("");
                var s = c.prepareStatement("select count(*) from auditoria.incidente_operativo where origen_id = ?")) {
            s.setObject(1, ORDEN);
            try (var r = s.executeQuery()) {
                r.next();
                return r.getInt(1);
            }
        }
    }
}
