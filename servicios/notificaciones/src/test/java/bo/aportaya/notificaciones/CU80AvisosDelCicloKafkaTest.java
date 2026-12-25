package bo.aportaya.notificaciones;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import java.util.Map;
import java.util.UUID;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.common.serialization.StringSerializer;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * B-42 · de punta a punta dentro del servicio: el proceso REAL de notificaciones (Spring Boot completo, sus listeners,
 * la fabrica de Kafka de la plataforma) contra un broker real y PostgreSQL real, conectado con el rol de produccion
 * {@code svc_notificaciones}. Se publican los eventos tal cual los publican aportes y nucleo-financiero (sobre del
 * outbox: {@code event_id}, {@code correlation_id}, {@code trace_id}) y se mira la base.
 *
 * <p>Cubre: un aporte aplicado deja UN envio en {@code cola_envio}; el aplicado duplicado (mismo {@code event_id}) y
 * re-emitido (otro id) no suman; y la traza del evento ({@code trace_id}) llega al evento que emite notificaciones
 * (B-28: el interceptor la pone en el MDC y el outbox la guarda en {@code metadatos}).
 *
 * <p>No cubre: aportes ni nucleo-financiero reales (los eventos se publican con el formato de sus pactos); eso es el
 * recorrido del stack local (H1.S3).
 */
class CU80AvisosDelCicloKafkaTest extends BaseDeAvisosPorKafka {

    @Test
    @DisplayName(
            "rls: Dado el proceso real de notificaciones · Cuando llegan por Kafka el cobro y el aplicado de un aporte (el aplicado dos veces y re-emitido) · Entonces hay UN envio en cola_envio y la traza del evento llega a lo que emite notificaciones")
    void unAporteAplicadoPorKafkaDejaUnAvisoEnLaCola() throws Exception {
        UUID usuario = usuario();
        UUID pago = UUID.randomUUID();
        UUID correlacion = UUID.randomUUID();
        String traza = UUID.randomUUID().toString();
        String prefijo = "APORTE_ACREDITADO:" + pago + ":%";
        String cobro =
                """
                {"pagoId":"%s","obligacionId":"%s","grupoId":"%s","usuarioId":"%s","participanteId":"%s",
                 "monto":"500.00","moneda":"BOB","canal":"BILLETERA_MOVIL","tipo":"APORTE_PERIODICO",
                 "grupoNombre":"Pasanaku sintetico","periodoNumero":2}
                """
                        .formatted(pago, UUID.randomUUID(), UUID.randomUUID(), usuario, UUID.randomUUID());
        String aplicado =
                """
                {"pagoId":"%s","obligacionId":"%s","grupoId":"%s","transaccionId":"%s","asientoId":"%s",
                 "monto":"500.00","moneda":"BOB","destino":"GRUPO"}
                """
                        .formatted(pago, UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());

        try (var productor = new KafkaProducer<String, String>(Map.of(
                ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, BaseDePrueba.kafka().getBootstrapServers(),
                ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class,
                ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, StringSerializer.class))) {
            publicar(productor, "aportaya.aportes.aporte_cobrado", UUID.randomUUID(), correlacion, traza, cobro);
            esperarHasta(
                    "los tres avisos preparados",
                    () -> contar(
                            "SELECT count(*)::int FROM notificaciones.notificacion WHERE clave_deduplicacion LIKE ?",
                            prefijo),
                    3);

            UUID idAplicado = UUID.randomUUID();
            UUID reemitido = UUID.randomUUID();
            String topico = "aportaya.nucleo_financiero.aporte_aplicado";
            publicar(productor, topico, idAplicado, correlacion, traza, aplicado);
            publicar(productor, topico, idAplicado, correlacion, traza, aplicado);
            publicar(productor, topico, reemitido, correlacion, traza, aplicado);
            esperarHasta(
                    "el re-emitido consumido (el ultimo de los tres)",
                    () -> contar(
                            "SELECT count(*)::int FROM notificaciones.evento_consumido WHERE id_evento = ?", reemitido),
                    1);
        }

        assertThat(contar(
                        """
                        SELECT count(*)::int FROM notificaciones.cola_envio c
                          JOIN notificaciones.envio_notificacion e ON e.id = c.envio_id
                          JOIN notificaciones.notificacion n ON n.id = e.notificacion_id
                         WHERE n.clave_deduplicacion LIKE ? AND e.canal = 'IN_APP' AND n.usuario_id = ?
                        """,
                        prefijo,
                        usuario))
                .isEqualTo(1);
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM notificaciones.notificacion
                         WHERE clave_deduplicacion LIKE ? AND correlation_id = ?
                        """,
                        prefijo,
                        correlacion))
                .isEqualTo(3);
        // B-28 dentro del servicio: el evento que emite notificaciones lleva la traza del que consumio.
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM notificaciones.evento_dominio
                         WHERE tipo = 'notificaciones.notificacion_encolada' AND metadatos->>'trace_id' = ?
                        """,
                        traza))
                .isEqualTo(1);
    }
}
