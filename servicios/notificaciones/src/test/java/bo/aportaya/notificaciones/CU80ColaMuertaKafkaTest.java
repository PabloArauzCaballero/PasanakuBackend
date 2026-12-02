package bo.aportaya.notificaciones;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import java.sql.Connection;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.common.serialization.StringSerializer;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * B-13 (REV-8) en el proceso real de notificaciones: un consumidor que falla por un permiso REAL de la base
 * ({@code REVOKE INSERT} a {@code svc_notificaciones}) no pierde el evento: agota los reintentos, queda en la cola
 * muerta y se cuenta; devuelto el permiso, el reproceso de la plataforma lo aplica una sola vez.
 */
class CU80ColaMuertaKafkaTest extends BaseDeAvisosPorKafka {

    @org.springframework.beans.factory.annotation.Autowired
    private bo.aportaya.plataforma.mensajeria.ReprocesoDeColaMuerta reproceso;

    @org.springframework.beans.factory.annotation.Autowired
    private io.micrometer.core.instrument.MeterRegistry metricas;

    private static void comoDueno(String sql) {
        try (Connection c = BaseDePrueba.conexion();
                var s = c.createStatement()) {
            s.execute(sql);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    @Test
    @DisplayName(
            "rls: Dado svc_notificaciones SIN permiso de INSERT en notificacion (REV-8) · Cuando llega un cobro · Entonces agota los reintentos y queda en la cola muerta sin perderse, y al devolver el permiso el reproceso deja los avisos UNA vez")
    void unConsumidorSinPermisoNoPierdeElEvento() throws Exception {
        UUID usuario = usuario();
        UUID pago = UUID.randomUUID();
        UUID evento = UUID.randomUUID();
        String prefijo = "APORTE_ACREDITADO:" + pago + ":%";
        String topico = "aportaya.aportes.aporte_cobrado";
        String cobro =
                """
                {"pagoId":"%s","obligacionId":"%s","grupoId":"%s","usuarioId":"%s","participanteId":"%s",
                 "monto":"75.50","moneda":"BOB","canal":"BILLETERA_MOVIL","tipo":"APORTE_PERIODICO",
                 "grupoNombre":"Pasanaku sintetico","periodoNumero":2}
                """
                        .formatted(pago, UUID.randomUUID(), UUID.randomUUID(), usuario, UUID.randomUUID());
        double antes = contadorColaMuerta(topico);

        comoDueno("REVOKE INSERT ON notificaciones.notificacion FROM svc_notificaciones");
        try {
            try (var productor = new KafkaProducer<String, String>(Map.of(
                    ProducerConfig.BOOTSTRAP_SERVERS_CONFIG,
                            BaseDePrueba.kafka().getBootstrapServers(),
                    ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class,
                    ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, StringSerializer.class))) {
                publicar(
                        productor,
                        topico,
                        evento,
                        UUID.randomUUID(),
                        UUID.randomUUID().toString(),
                        cobro);
            }
            // Agotados los reintentos, el evento queda en la DLT (se cuenta) y NADA quedo a medias en la base.
            esperarHasta("el cobro en la cola muerta", () -> (int) (contadorColaMuerta(topico) - antes), 1);
            assertThat(contar(
                            "SELECT count(*)::int FROM notificaciones.notificacion WHERE clave_deduplicacion LIKE ?",
                            prefijo))
                    .isZero();
            assertThat(contar("SELECT count(*)::int FROM notificaciones.evento_consumido WHERE id_evento = ?", evento))
                    .isZero();
        } finally {
            comoDueno("GRANT INSERT ON notificaciones.notificacion TO svc_notificaciones");
        }

        // Corregida la causa, operaciones reprocesa la cola muerta del topico (puede traer muertos de otras pruebas).
        assertThat(reproceso.reprocesar(topico, Duration.ofSeconds(60)).republicados())
                .isGreaterThanOrEqualTo(1);
        esperarHasta(
                "los tres avisos preparados tras el reproceso",
                () -> contar(
                        "SELECT count(*)::int FROM notificaciones.notificacion WHERE clave_deduplicacion LIKE ?",
                        prefijo),
                3);
        assertThat(contar("SELECT count(*)::int FROM notificaciones.evento_consumido WHERE id_evento = ?", evento))
                .isEqualTo(1);
    }

    private double contadorColaMuerta(String topico) {
        var contador = metricas.find("aportaya.kafka.cola_muerta")
                .tag("topico", topico)
                .counter();
        return contador == null ? 0.0 : contador.count();
    }
}
