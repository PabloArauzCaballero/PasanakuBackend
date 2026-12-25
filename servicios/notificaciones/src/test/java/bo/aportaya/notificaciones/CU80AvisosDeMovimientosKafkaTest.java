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
 * De punta a punta con Kafka real y el rol {@code svc_notificaciones}: un retiro pedido y otro de hace una semana se
 * publican ANTES de encender el servicio. Al encenderlo, los dos quedan en la app, cada uno con su fecha.
 */
@TestPropertySource(properties = "spring.application.name=notificaciones-movimientos")
class CU80AvisosDeMovimientosKafkaTest extends BaseDeAvisosPorKafka {

    private static final UUID RECIENTE = UUID.randomUUID();
    private static final UUID VIEJO = UUID.randomUUID();
    private static UUID persona;

    @BeforeAll
    static void retirosConElServicioApagado() throws Exception {
        persona = usuario();
        publicar(RECIENTE, Instant.now());
        publicar(VIEJO, Instant.now().minus(7, ChronoUnit.DAYS));
    }

    @Test
    @DisplayName(
            "rls: Dados un retiro recien pedido y uno de hace una semana, publicados con el servicio apagado · Cuando"
                    + " se enciende · Entonces la persona tiene los dos en la app y cada uno dice cuando fue")
    void avisaLosDosConSuFecha() {
        esperarHasta("los dos retiros consumidos", () -> consumidos(RECIENTE) + consumidos(VIEJO), 2);

        assertThat(contar(
                        "SELECT count(*)::int FROM notificaciones.bandeja_entrada WHERE usuario_id = ? AND titulo = 'Pediste un retiro'",
                        persona))
                .isEqualTo(2);
        assertThat(contar(
                        "SELECT count(DISTINCT left(resumen, 10))::int FROM notificaciones.bandeja_entrada WHERE usuario_id = ?",
                        persona))
                .isEqualTo(2);
    }

    private static int consumidos(UUID evento) {
        return contar("SELECT count(*)::int FROM notificaciones.evento_consumido WHERE id_evento = ?", evento);
    }

    private static void publicar(UUID evento, Instant cuando) throws Exception {
        var registro = new ProducerRecord<>(
                "aportaya.nucleo_financiero.retiro_solicitado",
                UUID.randomUUID().toString(),
                "{\"cuentaBilleteraId\":\"%s\",\"usuarioId\":\"%s\",\"titularTipo\":\"PERSONA\",\"monto\":\"400.00\",\"neto\":\"395.00\",\"moneda\":\"BOB\"}"
                        .formatted(UUID.randomUUID(), persona));
        for (var cabecera : Map.of(
                        "event_id", evento.toString(),
                        "correlation_id", UUID.randomUUID().toString(),
                        "trace_id", UUID.randomUUID().toString(),
                        "occurred_at", cuando.toString())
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
}
