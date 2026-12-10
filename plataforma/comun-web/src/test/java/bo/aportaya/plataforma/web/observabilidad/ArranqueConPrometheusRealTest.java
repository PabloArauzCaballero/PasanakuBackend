package bo.aportaya.plataforma.web.observabilidad;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.UUID;
import java.util.regex.Pattern;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.actuate.autoconfigure.metrics.CompositeMeterRegistryAutoConfiguration;
import org.springframework.boot.actuate.autoconfigure.metrics.MetricsAutoConfiguration;
import org.springframework.boot.actuate.autoconfigure.metrics.export.otlp.OtlpMetricsExportAutoConfiguration;
import org.springframework.boot.actuate.autoconfigure.observation.ObservationAutoConfiguration;
import org.springframework.boot.actuate.autoconfigure.observation.web.servlet.WebMvcObservationAutoConfiguration;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.autoconfigure.http.HttpMessageConvertersAutoConfiguration;
import org.springframework.boot.autoconfigure.web.servlet.DispatcherServletAutoConfiguration;
import org.springframework.boot.autoconfigure.web.servlet.ServletWebServerFactoryAutoConfiguration;
import org.springframework.boot.autoconfigure.web.servlet.WebMvcAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Configuration;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;

/**
 * H6.S1.M3 (tableros-por-rol), contra un Prometheus REAL (v3, receptor OTLP encendido) en Testcontainers: la app de
 * ensayo le empuja sus metricas por OTLP y se consultan las series por la API de Prometheus, no por el registro en
 * proceso. Verifica que ninguna serie lleva un UUID en una etiqueta: la etiqueta {@code uri} es la plantilla
 * ({@code /grupos/{id}}), nunca la URL cruda, o la cardinalidad de Prometheus se dispara.
 *
 * <p>Alcance honesto: Prometheus es real; el Collector no (Prometheus recibe directo, sin {@code otel-collector}), y la
 * app es la de ensayo de {@code comun-web}, no un servicio de negocio desplegado.
 */
@SpringBootTest(
        classes = ArranqueConPrometheusRealTest.Servicio.class,
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
            "management.otlp.metrics.export.enabled=true",
            "management.otlp.metrics.export.step=1s",
            "management.otlp.metrics.export.resource-attributes.service.name=ensayo-comun-web",
        })
class ArranqueConPrometheusRealTest {

    private static final String IMAGEN = "prom/prometheus:v3.5.0";

    private static GenericContainer<?> prometheus;

    @BeforeAll
    static void arrancarPrometheus() {
        prometheus = new GenericContainer<>(IMAGEN)
                .withCommand(
                        "--config.file=/etc/prometheus/prometheus.yml",
                        "--storage.tsdb.path=/prometheus",
                        "--web.enable-otlp-receiver")
                .withExposedPorts(9090)
                .waitingFor(Wait.forHttp("/-/ready").forPort(9090).withStartupTimeout(Duration.ofSeconds(90)));
        prometheus.start();
    }

    @AfterAll
    static void apagarPrometheus() {
        if (prometheus != null) prometheus.stop();
    }

    @DynamicPropertySource
    static void destino(DynamicPropertyRegistry r) {
        r.add(
                "management.otlp.metrics.export.url",
                () -> "http://" + prometheus.getHost() + ":" + prometheus.getMappedPort(9090)
                        + "/api/v1/otlp/v1/metrics");
    }

    @Configuration
    @RestController
    @ImportAutoConfiguration({
        ServletWebServerFactoryAutoConfiguration.class,
        DispatcherServletAutoConfiguration.class,
        WebMvcAutoConfiguration.class,
        HttpMessageConvertersAutoConfiguration.class,
        MetricsAutoConfiguration.class,
        CompositeMeterRegistryAutoConfiguration.class,
        OtlpMetricsExportAutoConfiguration.class,
        ObservationAutoConfiguration.class,
        WebMvcObservationAutoConfiguration.class,
    })
    static class Servicio {
        @GetMapping("/grupos/{id}")
        String grupo(@PathVariable String id) {
            return "ok";
        }
    }

    @LocalServerPort
    private int puerto;

    private final HttpClient cliente = HttpClient.newHttpClient();

    private String consultar(String rutaDeApi) throws Exception {
        var r = cliente.send(
                HttpRequest.newBuilder(URI.create(
                                "http://" + prometheus.getHost() + ":" + prometheus.getMappedPort(9090) + rutaDeApi))
                        .GET()
                        .build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(r.statusCode()).isEqualTo(200);
        return r.body();
    }

    @Test
    @DisplayName(
            "H6.S1.M3 · Dado una app que empuja metricas a Prometheus por OTLP y recibe /grupos/{uuid} distintos · Cuando se consultan las series en Prometheus · Entonces la etiqueta uri es /grupos/{id} y ninguna etiqueta de ninguna serie lleva un UUID")
    void ningunaSerieDePrometheusLlevaUnUuid() throws Exception {
        for (int i = 0; i < 5; i++) {
            var r = cliente.send(
                    HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + puerto + "/grupos/" + UUID.randomUUID()))
                            .GET()
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(r.statusCode()).isEqualTo(200);
        }

        // Se espera por CONDICION (la serie aparece en Prometheus), con tope: el paso de exportacion es de 1 s.
        String series = "";
        String consulta = "/api/v1/series?match[]="
                + URLEncoder.encode("{__name__=~\"http_server_requests.*\"}", StandardCharsets.UTF_8);
        long limite = System.nanoTime() + Duration.ofSeconds(30).toNanos();
        while (System.nanoTime() < limite) {
            series = consultar(consulta);
            if (series.contains("/grupos/{id}")) break;
            Thread.sleep(250);
        }

        assertThat(series).as("series de http_server_requests en Prometheus").contains("/grupos/{id}");
        var uuid = Pattern.compile(
                "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}", Pattern.CASE_INSENSITIVE);
        assertThat(uuid.matcher(series).find())
                .as("algun UUID en una etiqueta de las series")
                .isFalse();

        // Y en TODAS las series que Prometheus tiene, no solo en las de http: ninguna etiqueta lleva un UUID.
        String todas =
                consultar("/api/v1/series?match[]=" + URLEncoder.encode("{__name__=~\".+\"}", StandardCharsets.UTF_8));
        assertThat(uuid.matcher(todas).find())
                .as("algun UUID en una etiqueta de cualquier serie")
                .isFalse();
    }
}
