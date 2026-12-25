package bo.aportaya.plataforma.mensajeria;

import bo.aportaya.plataforma.dominio.Traza;
import java.nio.charset.StandardCharsets;
import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.header.Header;
import org.slf4j.MDC;
import org.springframework.kafka.listener.RecordInterceptor;

/**
 * Propaga el trace_id y correlation_id del evento Kafka al MDC de SLF4J
 * para que los hilos de los consumidores tengan trazabilidad completa de punta a punta.
 *
 * <p><b>Es {@code RecordInterceptor<Object, Object>} a proposito</b> (B-28 / B5): la auto-configuracion de Kafka de
 * Spring Boot 3.5 lo pide como {@code ObjectProvider<RecordInterceptor<Object, Object>>}, y Spring resuelve ese
 * proveedor por tipo GENERICO. Declarado como {@code <String, String>} el bean existia pero la fabrica de listeners
 * nunca lo recibia, y todo consumidor registraba {@code traza=sin-traza} aunque el evento trajera {@code trace_id}
 * ({@code TrazaKafkaTest}). Solo lee cabeceras: no le importa el tipo de la clave ni del valor.
 */
public class InterceptorDeTrazaKafka implements RecordInterceptor<Object, Object> {

    private static final String CLAVE_TRAZA = "trazaId";
    private static final String CLAVE_CORRELATION = "correlationId";

    @Override
    public ConsumerRecord<Object, Object> intercept(
            ConsumerRecord<Object, Object> record, Consumer<Object, Object> consumer) {
        // R12-03 (REV-12): la misma regla que la cabecera HTTP (Traza.canonico). Un valor que no cumple no entra al
        // MDC —con un salto de linea forjaba lineas en la consola y rompia el JSON del appender estructurado— ni,
        // desde el MDC, al outbox. Se cae a correlation_id; si tampoco sirve, el MDC queda sin traza.
        String correlationId =
                Traza.canonico(extraerCabecera(record, "correlation_id")).orElse(null);
        String traceId = Traza.canonico(extraerCabecera(record, "trace_id")).orElse(correlationId);
        if (traceId != null && !traceId.isBlank()) {
            MDC.put(CLAVE_TRAZA, traceId);
        }
        if (correlationId != null && !correlationId.isBlank()) {
            MDC.put(CLAVE_CORRELATION, correlationId);
        }
        return record;
    }

    @Override
    public void success(ConsumerRecord<Object, Object> record, Consumer<Object, Object> consumer) {
        MDC.remove(CLAVE_TRAZA);
        MDC.remove(CLAVE_CORRELATION);
    }

    @Override
    public void failure(ConsumerRecord<Object, Object> record, Exception exception, Consumer<Object, Object> consumer) {
        MDC.remove(CLAVE_TRAZA);
        MDC.remove(CLAVE_CORRELATION);
    }

    private static String extraerCabecera(ConsumerRecord<Object, Object> record, String nombre) {
        if (record == null || record.headers() == null) {
            return null;
        }
        Header h = record.headers().lastHeader(nombre);
        if (h != null && h.value() != null) {
            return new String(h.value(), StandardCharsets.UTF_8);
        }
        return null;
    }
}
