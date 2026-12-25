package bo.aportaya.notificaciones;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.serialization.StringSerializer;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

/**
 * De punta a punta con Kafka real y el rol {@code svc_notificaciones}: el expediente se abrio hace tres dias, con el servicio
 * apagado. Al encenderlo, el aviso se guarda y el plazo empieza a contar recien ahi.
 */
@TestPropertySource(properties = "spring.application.name=notificaciones-expedientes")
class CU80AvisosDelExpedienteKafkaTest extends BaseDeAvisosPorKafka {

    private static final UUID EXPEDIENTE = UUID.randomUUID();
    private static UUID persona;
    private static Instant antesDeEncender;

    @BeforeAll
    static void expedienteConElServicioApagado() throws Exception {
        persona = usuario();
        antesDeEncender = Instant.now();
        var registro = new ProducerRecord<>(
                "aportaya.garantia.incumplimiento_declarado",
                EXPEDIENTE.toString(),
                "{\"expedienteId\":\"%s\",\"codigoExpediente\":\"EXP-K\",\"usuarioId\":\"%s\",\"tipo\":\"APORTE_IMPAGO\",\"monto\":\"500.00\",\"moneda\":\"BOB\",\"diasHabilesDeDescargo\":\"5\"}"
                        .formatted(EXPEDIENTE, persona));
        for (var cabecera : Map.of(
                        "event_id", UUID.randomUUID().toString(),
                        "correlation_id", UUID.randomUUID().toString(),
                        "trace_id", UUID.randomUUID().toString(),
                        "occurred_at", Instant.now().minus(3, ChronoUnit.DAYS).toString())
                .entrySet()) {
            registro.headers().add(cabecera.getKey(), cabecera.getValue().getBytes(StandardCharsets.UTF_8));
        }
        try (var productor = new KafkaProducer<String, String>(
                Map.of(
                        "bootstrap.servers",
                        bo.aportaya.plataforma.pruebas.BaseDePrueba.kafka().getBootstrapServers()),
                new StringSerializer(),
                new StringSerializer())) {
            productor.send(registro).get(30, TimeUnit.SECONDS);
        }
    }

    @Test
    @DisplayName(
            "rls: Dado un expediente abierto hace tres dias con el servicio apagado · Cuando se enciende · Entonces la"
                    + " persona tiene el aviso, y la constancia cuenta el plazo desde que se guardo")
    void elPlazoCorreDesdeElAviso() {
        esperarHasta("la constancia", CU80AvisosDelExpedienteKafkaTest::constanciasDesdeQueSeGuardo, 1);

        assertThat(contar(
                        "SELECT count(*)::int FROM notificaciones.bandeja_entrada WHERE usuario_id = ? AND titulo = 'Tenés plazo para contarnos qué pasó'",
                        persona))
                .isEqualTo(1);
    }

    private static int constanciasDesdeQueSeGuardo() {
        return contar(
                """
                SELECT count(*)::int FROM notificaciones.evento_dominio
                 WHERE tipo = 'notificaciones.aviso_guardado' AND agregado_id = ?
                   AND (payload->>'guardadoEn')::timestamptz >= '%s'::timestamptz
                   AND (payload->>'fechaLimite')::timestamptz > (payload->>'guardadoEn')::timestamptz + interval '5 days'
                """
                        .formatted(antesDeEncender),
                EXPEDIENTE);
    }
}
