package bo.aportaya.plataforma.web.observabilidad;

import static org.assertj.core.api.Assertions.assertThat;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.registry.otlp.OtlpMeterRegistry;
import io.micrometer.tracing.Tracer;
import java.io.IOException;
import java.net.ServerSocket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.actuate.autoconfigure.metrics.CompositeMeterRegistryAutoConfiguration;
import org.springframework.boot.actuate.autoconfigure.metrics.MetricsAutoConfiguration;
import org.springframework.boot.actuate.autoconfigure.metrics.export.otlp.OtlpMetricsExportAutoConfiguration;
import org.springframework.boot.actuate.autoconfigure.observation.ObservationAutoConfiguration;
import org.springframework.boot.actuate.autoconfigure.observation.web.servlet.WebMvcObservationAutoConfiguration;
import org.springframework.boot.actuate.autoconfigure.opentelemetry.OpenTelemetryAutoConfiguration;
import org.springframework.boot.actuate.autoconfigure.tracing.MicrometerTracingAutoConfiguration;
import org.springframework.boot.actuate.autoconfigure.tracing.OpenTelemetryTracingAutoConfiguration;
import org.springframework.boot.actuate.autoconfigure.tracing.otlp.OtlpTracingAutoConfiguration;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.autoconfigure.http.HttpMessageConvertersAutoConfiguration;
import org.springframework.boot.autoconfigure.web.servlet.DispatcherServletAutoConfiguration;
import org.springframework.boot.autoconfigure.web.servlet.ServletWebServerFactoryAutoConfiguration;
import org.springframework.boot.autoconfigure.web.servlet.WebMvcAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * H6.S2.M3 (tableros-por-rol), prueba REAL de «el Collector cae y el servicio sigue respondiendo».
 *
 * <p>Un servidor HTTP de verdad (puerto aleatorio) con los dos exportadores OTLP encendidos —trazas con muestreo total
 * y metricas con paso de 1 s— apuntando a un puerto donde NO escucha nadie. Durante mas de dos pasos de exportacion
 * se pide un endpoint y todas las respuestas tienen que ser 200 y sin demora: el exportador es asincrono y no esta en
 * el camino de la peticion. Es el Collector apagado de verdad (puerto cerrado: conexion rechazada), no un mock.
 *
 * <p>Alcance honesto: es el pipeline de observabilidad de {@code comun-web} con una ruta de ensayo, no un servicio de
 * negocio desplegado. No ejercita el Collector, Prometheus ni Tempo reales.
 */
@SpringBootTest(
        classes = ColectorCaidoWebTest.Servicio.class,
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
            "management.otlp.tracing.export.enabled=true",
            "management.tracing.sampling.probability=1.0",
            "management.otlp.metrics.export.enabled=true",
            "management.otlp.metrics.export.step=1s",
            "management.otlp.tracing.timeout=500ms",
            "management.otlp.tracing.connect-timeout=500ms",
        })
class ColectorCaidoWebTest {

    private static final int PUERTO_MUERTO = puertoLibre();

    @org.springframework.test.context.DynamicPropertySource
    static void colectorApagado(org.springframework.test.context.DynamicPropertyRegistry r) {
        r.add("management.otlp.tracing.endpoint", () -> "http://127.0.0.1:" + PUERTO_MUERTO + "/v1/traces");
        r.add("management.otlp.metrics.export.url", () -> "http://127.0.0.1:" + PUERTO_MUERTO + "/v1/metrics");
    }

    /** Un puerto que existio un instante y se cerro: nadie escucha, la conexion se rechaza. */
    private static int puertoLibre() {
        try (ServerSocket s = new ServerSocket(0)) {
            return s.getLocalPort();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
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
        MicrometerTracingAutoConfiguration.class,
        OpenTelemetryAutoConfiguration.class,
        OpenTelemetryTracingAutoConfiguration.class,
        OtlpTracingAutoConfiguration.class,
    })
    static class Servicio {
        @GetMapping("/ping")
        String ping() {
            return "ok";
        }

        @GetMapping("/grupos/{id}")
        String grupo(@org.springframework.web.bind.annotation.PathVariable String id) {
            return "ok";
        }
    }

    @LocalServerPort
    private int puerto;

    @Autowired
    private MeterRegistry metricas;

    @Autowired
    private Tracer tracer;

    @Test
    @DisplayName(
            "Dado el Collector apagado y los exportadores OTLP encendidos · Cuando se piden endpoints durante mas de dos pasos de exportacion · Entonces todas las respuestas son 200 y ninguna se demora")
    void conElColectorCaidoElServicioSigueRespondiendo200() throws Exception {
        // Los exportadores estan de verdad cableados: si no, la prueba pasaria porque no hay nada que exportar.
        assertThat(tracer).isNotNull();
        assertThat(metricas).isInstanceOf(OtlpMeterRegistry.class);

        var cliente =
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
        var pedido = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + puerto + "/ping"))
                .timeout(Duration.ofSeconds(2))
                .GET()
                .build();

        long inicio = System.nanoTime();
        int respuestas = 0;
        long peor = 0;
        while (System.nanoTime() - inicio < Duration.ofMillis(3500).toNanos()) {
            long t0 = System.nanoTime();
            var r = cliente.send(pedido, HttpResponse.BodyHandlers.ofString());
            peor = Math.max(peor, Duration.ofNanos(System.nanoTime() - t0).toMillis());
            assertThat(r.statusCode()).isEqualTo(200);
            assertThat(r.body()).isEqualTo("ok");
            respuestas++;
        }

        assertThat(respuestas).isGreaterThan(20);
        // Una peticion que esperara al exportador tardaria el timeout (500 ms) o mas.
        assertThat(peor).as("la peor respuesta, en ms").isLessThan(450);
    }

    @Test
    @DisplayName(
            "H6.S1.M3 · Dado tres peticiones a /grupos/{uuid} distintos y una a una ruta inexistente · Cuando se leen las series de http.server.requests · Entonces la etiqueta uri es la plantilla (o NOT_FOUND) y ninguna etiqueta lleva un UUID")
    void laEtiquetaDeRutaEsLaPlantillaNuncaLaUrlCruda() throws Exception {
        var cliente = HttpClient.newHttpClient();
        for (int i = 0; i < 3; i++) {
            var id = java.util.UUID.randomUUID();
            var r = cliente.send(
                    HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + puerto + "/grupos/" + id))
                            .GET()
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(r.statusCode()).isEqualTo(200);
        }
        var inexistente = cliente.send(
                HttpRequest.newBuilder(
                                URI.create("http://127.0.0.1:" + puerto + "/no-existe/" + java.util.UUID.randomUUID()))
                        .GET()
                        .build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(inexistente.statusCode()).isEqualTo(404);

        var uris = metricas.find("http.server.requests").meters().stream()
                .map(m -> m.getId().getTag("uri"))
                .filter(java.util.Objects::nonNull)
                .collect(java.util.stream.Collectors.toSet());
        var uuid = java.util.regex.Pattern.compile(
                "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}",
                java.util.regex.Pattern.CASE_INSENSITIVE);

        assertThat(uris).contains("/grupos/{id}");
        assertThat(uris).noneMatch(u -> uuid.matcher(u).find());
        assertThat(uris).noneMatch(u -> u.contains("/no-existe/"));
    }
}
