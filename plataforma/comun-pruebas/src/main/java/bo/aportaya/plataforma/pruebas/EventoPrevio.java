package bo.aportaya.plataforma.pruebas;

import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.serialization.StringSerializer;

/**
 * Lo comun de «encender un servicio no pierde lo publicado mientras estuvo apagado»: publicar en el broker real ANTES de que
 * arranque el contexto y esperar la marca de {@code evento_consumido} que deja el oyente.
 *
 * <p>La prueba que lo usa no fuerza {@code auto-offset-reset}: vale el de {@code application.yml}, que es lo que se prueba.
 */
public final class EventoPrevio {

    private static final Duration MAXIMO = Duration.ofSeconds(60);

    private EventoPrevio() {}

    /** Publica con las cabeceras del relevo del outbox y espera la confirmacion del broker. Devuelve el id del evento. */
    public static UUID publicar(String tema, String cuerpo) {
        UUID evento = UUID.randomUUID();
        var registro = new ProducerRecord<>(tema, UUID.randomUUID().toString(), cuerpo);
        registro.headers()
                .add("event_id", evento.toString().getBytes(StandardCharsets.UTF_8))
                .add("correlation_id", UUID.randomUUID().toString().getBytes(StandardCharsets.UTF_8))
                .add("trace_id", UUID.randomUUID().toString().getBytes(StandardCharsets.UTF_8))
                .add("occurred_at", Instant.now().toString().getBytes(StandardCharsets.UTF_8));
        try (var productor = new KafkaProducer<String, String>(
                Map.of("bootstrap.servers", BaseDePrueba.kafka().getBootstrapServers()),
                new StringSerializer(),
                new StringSerializer())) {
            productor.send(registro).get(30, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        } catch (Exception e) {
            throw new IllegalStateException("No se pudo publicar en " + tema, e);
        }
        return evento;
    }

    /** Espera por condicion a que {@code esquema} haya marcado {@code id} una vez. */
    public static void esperarConsumo(String esquema, UUID id) {
        Espera.hasta(
                MAXIMO,
                Duration.ofMillis(200),
                esquema + " no consumio lo publicado antes de encenderse",
                () -> contarEn(esquema, "SELECT count(*) FROM evento_consumido WHERE id_evento = ?", id) == 1);
    }

    public static int contar(String sql, Object... parametros) {
        return contarEn(null, sql, parametros);
    }

    private static int contarEn(String esquema, String sql, Object... parametros) {
        try (Connection c = BaseDePrueba.conexion()) {
            if (esquema != null) {
                c.setSchema(esquema);
            }
            try (PreparedStatement s = c.prepareStatement(sql)) {
                for (int i = 0; i < parametros.length; i++) {
                    s.setObject(i + 1, parametros[i]);
                }
                try (ResultSet r = s.executeQuery()) {
                    r.next();
                    return r.getInt(1);
                }
            }
        } catch (SQLException e) {
            throw new IllegalStateException(e);
        }
    }
}
