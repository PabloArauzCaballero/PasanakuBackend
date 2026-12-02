package bo.aportaya.plataforma.mensajeria;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.MDC;

class InterceptorDeTrazaKafkaTest {

    private static final String TRAZA = "85cba161-e67e-4462-86dd-b7546dae3215";
    private static final String CORRELACION = "d0000000-0000-4000-8000-000000000001";

    private final InterceptorDeTrazaKafka interceptor = new InterceptorDeTrazaKafka();

    @BeforeEach
    @AfterEach
    void limpiar() {
        MDC.clear();
    }

    private static ConsumerRecord<Object, Object> registro(String traza, String correlacion) {
        var record = new ConsumerRecord<Object, Object>("test-topic", 0, 0L, "key", "value");
        if (traza != null) {
            record.headers().add("trace_id", traza.getBytes(StandardCharsets.UTF_8));
        }
        if (correlacion != null) {
            record.headers().add("correlation_id", correlacion.getBytes(StandardCharsets.UTF_8));
        }
        return record;
    }

    @Test
    void propagaTrazaYCorrelationAlMdc() {
        var record = registro(TRAZA, CORRELACION);

        interceptor.intercept(record, null);

        assertThat(MDC.get("trazaId")).isEqualTo(TRAZA);
        assertThat(MDC.get("correlationId")).isEqualTo(CORRELACION);

        interceptor.success(record, null);
        assertThat(MDC.get("trazaId")).isNull();
        assertThat(MDC.get("correlationId")).isNull();
    }

    @Test
    void siFaltaTraceIdUsaCorrelationId() {
        var record = registro(null, CORRELACION);

        interceptor.intercept(record, null);

        assertThat(MDC.get("trazaId")).isEqualTo(CORRELACION);
        assertThat(MDC.get("correlationId")).isEqualTo(CORRELACION);

        interceptor.failure(record, new RuntimeException("boom"), null);
        assertThat(MDC.get("trazaId")).isNull();
    }

    @Test
    @DisplayName("los 32 hex de NGINX se normalizan a UUID canonico, como en HTTP")
    void normalizaLosHexDeNginx() {
        interceptor.intercept(registro("85CBA161E67E446286DDB7546DAE3215", CORRELACION), null);

        assertThat(MDC.get("trazaId")).isEqualTo(TRAZA);
    }

    @ParameterizedTest(name = "trace_id «{0}»")
    @ValueSource(
            strings = {
                "traza-123",
                "abc\n2026-12-02 INFO linea forjada",
                "\"},\"nivel\":\"ERROR",
                "1-1-1-1-1",
                "85cba161-e67e-4462-86dd-b7546dae3215\r\nFALSA"
            })
    @DisplayName(
            "R12-03: un trace_id que no es UUID NO entra al MDC (no forja lineas ni rompe el JSON); se usa el correlation_id")
    void unTraceIdInvalidoNoEntraAlMdc(String hostil) {
        interceptor.intercept(registro(hostil, CORRELACION), null);

        assertThat(MDC.get("trazaId")).isEqualTo(CORRELACION);
    }

    @Test
    @DisplayName("R12-03: si tampoco el correlation_id es valido, el MDC queda sin traza (el log dice sin-traza)")
    void sinNingunValidoNoHayTraza() {
        interceptor.intercept(registro("x\ny", "z\nw"), null);

        assertThat(MDC.get("trazaId")).isNull();
        assertThat(MDC.get("correlationId")).isNull();
    }
}
