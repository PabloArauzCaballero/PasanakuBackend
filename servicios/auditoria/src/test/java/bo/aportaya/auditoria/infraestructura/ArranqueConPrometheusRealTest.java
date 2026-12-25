package bo.aportaya.auditoria.infraestructura;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;

/**
 * H6.S3.M4 (tableros-por-rol), la parte que se puede ejercitar de verdad: {@link ConsultaPrometheus} contra un
 * Prometheus REAL (v3.5.0 en Testcontainers), no contra el doble de {@code PrometheusDobleTest}. Se mira que la consulta
 * de la que cuelga cada indicador de OPERACION devuelve lo que Prometheus responde, que una serie inexistente es CERO
 * real y no «sin fuente», y que con el Prometheus apagado de verdad (no un mock) el indicador sale sin fuente.
 *
 * <p>Usa la serie que Prometheus se mide a si mismo ({@code prometheus_http_requests_total}); no empuja trafico de un
 * servicio de negocio. No cubre el endpoint {@code GET /indicadores} ni la pantalla.
 */
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class ArranqueConPrometheusRealTest {

    private static GenericContainer<?> prometheus;
    private static ConsultaPrometheus consulta;

    @BeforeAll
    static void arrancar() {
        prometheus = new GenericContainer<>("prom/prometheus:v3.5.0")
                .withExposedPorts(9090)
                .waitingFor(Wait.forHttp("/-/ready").forPort(9090).withStartupTimeout(Duration.ofSeconds(90)));
        prometheus.start();
        consulta = new ConsultaPrometheus(
                "http://" + prometheus.getHost() + ":" + prometheus.getMappedPort(9090), Duration.ofSeconds(3));
    }

    @AfterAll
    static void apagar() {
        if (prometheus != null && prometheus.isRunning()) prometheus.stop();
    }

    @Test
    @Order(1)
    @DisplayName(
            "correcto: una serie que existe llega como muestra con su valor (suma) · y una consulta valida sin series es CERO real, no «sin fuente»")
    void correctoYSinSeries() throws Exception {
        BigDecimal suma = BigDecimal.ZERO;
        long limite = System.nanoTime() + Duration.ofSeconds(60).toNanos();
        // Se espera por CONDICION: la primera raspa de Prometheus a si mismo ocurre en el primer intervalo.
        while (System.nanoTime() < limite) {
            var r = consulta.consultar("sum(prometheus_http_requests_total)", Instant.now());
            assertThat(r).as("Prometheus responde").isPresent();
            suma = r.get().stream().map(ConsultaPrometheus.Muestra::valor).reduce(BigDecimal.ZERO, BigDecimal::add);
            if (suma.signum() > 0) break;
            Thread.sleep(500);
        }
        assertThat(suma).as("suma de prometheus_http_requests_total").isPositive();

        var sinSeries = consulta.consultar("sum(metrica_que_nadie_emite)", Instant.now());
        assertThat(sinSeries)
                .as("consulta valida sin series: la consulta corrio")
                .isPresent();
        assertThat(sinSeries.get()).isEmpty();
    }

    @Test
    @Order(2)
    @DisplayName(
            "limite e invalido: NaN por dividir cero se descarta (no es un valor) · un PromQL invalido (400) y una URL en blanco salen sin fuente")
    void limiteEInvalido() {
        var nan = consulta.consultar("vector(0) / vector(0)", Instant.now());
        assertThat(nan).isPresent();
        assertThat(nan.get()).isEmpty();

        assertThat(consulta.consultar("sum(((", Instant.now()))
                .as("PromQL invalido: HTTP 400")
                .isEmpty();
        assertThat(new ConsultaPrometheus("", Duration.ofSeconds(1)).consultar("up", Instant.now()))
                .as("sin URL configurada")
                .isEmpty();
    }

    @Test
    @Order(3)
    @DisplayName(
            "invalido: con el Prometheus apagado de verdad la consulta no lanza y sale sin fuente (conexion rechazada), en menos que el plazo")
    void conPrometheusCaidoSaleSinFuente() {
        prometheus.stop();
        long t0 = System.nanoTime();
        var r = consulta.consultar("sum(prometheus_http_requests_total)", Instant.now());
        long ms = Duration.ofNanos(System.nanoTime() - t0).toMillis();

        assertThat(r).isEmpty();
        assertThat(ms).as("no espera mas que el plazo de 3 s").isLessThan(3500);
    }
}
