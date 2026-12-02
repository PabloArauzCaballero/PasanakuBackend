package bo.aportaya.notificaciones;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import java.util.Map;
import java.util.UUID;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.common.serialization.StringSerializer;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

/**
 * R12-14 (REV-12) · encender el consumidor de avisos NO pierde lo publicado mientras estuvo apagado.
 *
 * <p>El cobro se publica en el {@code @BeforeAll}, ANTES de que arranque el contexto de Spring (el consumidor no
 * existe todavia). Con {@code spring.application.name} propio, los grupos de consumo ({@code <app>-avisos-*}) son
 * NUEVOS: no tienen offsets, que es justo el estado de un primer encendido o de offsets vencidos. El valor de
 * {@code auto-offset-reset} NO se fuerza aca (la base ya no lo fuerza): vale el de {@code application.yml}. Con el
 * {@code latest} de Kafka por omision, el cobro nunca se ve y esta prueba queda roja esperando los tres avisos.
 *
 * <p>No cubre: el corte por antiguedad del cobro (no avisar cobros viejos tras un apagado largo) — es decision del
 * dueño de CU-80 y no se inventa el plazo.
 */
@TestPropertySource(properties = "spring.application.name=notificaciones-encendido")
class CU80EncendidoSinOffsetsKafkaTest extends BaseDeAvisosPorKafka {

    private static UUID usuario;
    private static UUID pago;

    @BeforeAll
    static void cobroPublicadoConElConsumidorApagado() throws Exception {
        usuario = usuario();
        pago = UUID.randomUUID();
        String cobro =
                """
                {"pagoId":"%s","obligacionId":"%s","grupoId":"%s","usuarioId":"%s","participanteId":"%s",
                 "monto":"500.00","moneda":"BOB","canal":"BILLETERA_MOVIL","tipo":"APORTE_PERIODICO",
                 "grupoNombre":"Pasanaku sintetico","periodoNumero":2}
                """
                        .formatted(pago, UUID.randomUUID(), UUID.randomUUID(), usuario, UUID.randomUUID());
        try (var productor = productor()) {
            publicar(
                    productor,
                    "aportaya.aportes.aporte_cobrado",
                    UUID.randomUUID(),
                    UUID.randomUUID(),
                    UUID.randomUUID().toString(),
                    cobro);
        }
    }

    @Test
    @DisplayName(
            "rls: Dado un aporte cobrado publicado mientras el consumidor de avisos estaba apagado y sus grupos sin offsets · Cuando el consumidor se enciende con el offset del archivo y llega el aplicado · Entonces el aviso se prepara y queda UN envio en cola_envio")
    void encenderNoPierdeElCobroPublicadoAntes() throws Exception {
        String prefijo = "APORTE_ACREDITADO:" + pago + ":%";
        esperarHasta(
                "los tres avisos preparados del cobro publicado ANTES de encender",
                () -> contar(
                        "SELECT count(*)::int FROM notificaciones.notificacion WHERE clave_deduplicacion LIKE ?",
                        prefijo),
                3);

        String aplicado =
                """
                {"pagoId":"%s","obligacionId":"%s","grupoId":"%s","transaccionId":"%s","asientoId":"%s",
                 "monto":"500.00","moneda":"BOB","destino":"GRUPO"}
                """
                        .formatted(pago, UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());
        UUID idAplicado = UUID.randomUUID();
        try (var productor = productor()) {
            publicar(
                    productor,
                    "aportaya.nucleo_financiero.aporte_aplicado",
                    idAplicado,
                    UUID.randomUUID(),
                    UUID.randomUUID().toString(),
                    aplicado);
        }
        esperarHasta(
                "el aplicado consumido",
                () -> contar(
                        "SELECT count(*)::int FROM notificaciones.evento_consumido WHERE id_evento = ?", idAplicado),
                1);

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
    }

    private static KafkaProducer<String, String> productor() {
        return new KafkaProducer<>(Map.of(
                ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, BaseDePrueba.kafka().getBootstrapServers(),
                ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class,
                ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, StringSerializer.class));
    }
}
