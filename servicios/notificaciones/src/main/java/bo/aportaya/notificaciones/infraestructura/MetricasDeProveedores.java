package bo.aportaya.notificaciones.infraestructura;

import bo.aportaya.notificaciones.dominio.GobiernoDeProveedor.Medicion;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * E6 · La latencia y la tasa de error de cada proveedor en las últimas 24 horas, leídas de Prometheus (las mide {@code
 * MedicionDeProveedores}). Con timeout y degradación declarada: sin Prometheus, o sin llamadas en la ventana, no hay
 * número. Un proveedor sin medir no es un proveedor en cero.
 */
@Component
public class MetricasDeProveedores {

    private static final Logger LOG = LoggerFactory.getLogger(MetricasDeProveedores.class);
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String METRICA = "aportaya_mensajeria_llamadas_milliseconds";

    private final HttpClient http;
    private final String base;
    private final Duration plazo;

    public MetricasDeProveedores(
            @Value("${aportaya.prometheus.url:}") String base,
            @Value("${aportaya.prometheus.timeout:PT2S}") Duration plazo) {
        this.base = base.endsWith("/") ? base.substring(0, base.length() - 1) : base;
        this.plazo = plazo;
        this.http = HttpClient.newBuilder().connectTimeout(plazo).build();
    }

    /** Vacío: la fuente no respondió. Un proveedor ausente del mapa no tuvo llamadas en la ventana. */
    public Optional<Map<String, Medicion>> delUltimoDia() {
        if (base.isBlank()) {
            return Optional.empty();
        }
        var total = porProveedor("sum by (proveedor) (increase(" + METRICA + "_count[24h]))");
        var malas = total.flatMap(t ->
                porProveedor("sum by (proveedor) (increase(" + METRICA + "_count{resultado!=\"ACEPTADO\"}[24h]))"));
        var p95 = malas.flatMap(m -> porProveedor(
                "histogram_quantile(0.95, sum by (proveedor, le) (increase(" + METRICA + "_bucket[24h])))"));
        if (p95.isEmpty()) {
            return Optional.empty();
        }
        Map<String, Medicion> salida = new HashMap<>();
        total.get().forEach((proveedor, llamadas) -> {
            if (llamadas.signum() > 0) {
                BigDecimal error = malas.get()
                        .getOrDefault(proveedor, BigDecimal.ZERO)
                        .multiply(BigDecimal.valueOf(100))
                        .divide(llamadas, 2, RoundingMode.HALF_UP);
                salida.put(
                        proveedor,
                        new Medicion(
                                Optional.ofNullable(p95.get().get(proveedor))
                                        .map(v -> v.setScale(0, RoundingMode.HALF_UP)
                                                .intValue()),
                                Optional.of(error)));
            }
        });
        return Optional.of(Map.copyOf(salida));
    }

    private Optional<Map<String, BigDecimal>> porProveedor(String promql) {
        URI uri = URI.create(base + "/api/v1/query?query=" + URLEncoder.encode(promql, StandardCharsets.UTF_8));
        try {
            HttpResponse<String> r = http.send(
                    HttpRequest.newBuilder(uri).timeout(plazo).GET().build(), HttpResponse.BodyHandlers.ofString());
            JsonNode cuerpo = r.statusCode() == 200 ? JSON.readTree(r.body()) : null;
            if (cuerpo == null || !"success".equals(cuerpo.path("status").asText())) {
                LOG.warn("prometheus respondio {}: los proveedores salen sin medicion", r.statusCode());
                return Optional.empty();
            }
            Map<String, BigDecimal> valores = new HashMap<>();
            for (JsonNode serie : cuerpo.path("data").path("result")) {
                String valor = serie.path("value").path(1).asText("");
                String proveedor = serie.path("metric").path("proveedor").asText("");
                // NaN e Inf salen de dividir por cero en PromQL: son la ausencia de un valor.
                if (!proveedor.isEmpty() && !valor.isEmpty() && !valor.contains("NaN") && !valor.contains("Inf")) {
                    valores.put(proveedor, new BigDecimal(valor));
                }
            }
            return Optional.of(valores);
        } catch (IOException | NumberFormatException fallo) {
            LOG.warn("prometheus no disponible: {}", fallo.getClass().getSimpleName());
            return Optional.empty();
        } catch (InterruptedException interrumpido) {
            Thread.currentThread().interrupt();
            return Optional.empty();
        }
    }
}
