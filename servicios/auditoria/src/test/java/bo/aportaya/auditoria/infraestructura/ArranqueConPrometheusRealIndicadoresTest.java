package bo.aportaya.auditoria.infraestructura;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import bo.aportaya.auditoria.aplicacion.ConsultasDeTrafico;
import bo.aportaya.auditoria.aplicacion.IndicadoresDeOperacion;
import bo.aportaya.plataforma.dominio.Indicador;
import bo.aportaya.plataforma.dominio.PeriodoDeTablero;
import bo.aportaya.plataforma.mensajeria.CalculadorDeIndicadores.Calculado;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;

/**
 * H6.S3.M4 (tableros-por-rol) y H1.S4.M3 (dec4): el indicador de OPERACION completo, {@link IndicadoresDeOperacion},
 * contra un Prometheus REAL (v3.5.0) cuyo TSDB se cargo por backfill ({@code promtool tsdb create-blocks-from
 * openmetrics}) con trafico sintetico de un dia CERRADO. Esto resuelve lo que el E2E de dec4 no podia: el tablero
 * calcula sobre un periodo cerrado y un Prometheus recien levantado solo tiene datos de hoy, asi que sin backfill la
 * comparacion pantalla = consulta daba cero por construccion.
 *
 * <p>El dia es 2026-12-08 (La Paz); a 20 solicitudes por minuto (16 con 200, 3 con 404, 1 con 500) el dia suma 28 800,
 * con 5 % de 5xx, y el histograma pone 70 % bajo 0,1 s, 95 % bajo 0,5 s y 100 % bajo 1 s. Los datos son SINTETICOS y se
 * declaran asi: no son trafico de ningun servicio. {@code increase()} extrapola en los bordes, por eso se compara con
 * tolerancia de 1 %.
 */
class ArranqueConPrometheusRealIndicadoresTest {

    private static final Instant DESDE = Instant.parse("2026-12-08T03:00:00Z");
    private static final Instant HASTA = Instant.parse("2026-12-09T05:00:00Z");

    private static GenericContainer<?> prometheus;
    private static Map<String, Indicador> porCodigo;

    @BeforeAll
    static void arrancarConDatosDeUnDiaCerrado() {
        prometheus = new GenericContainer<>("prom/prometheus:v3.5.0")
                .withExposedPorts(9090)
                .withCreateContainerCmdModifier(cmd -> cmd.withEntrypoint("/bin/sh"))
                .withCommand("-c", guion())
                .waitingFor(Wait.forHttp("/-/ready").forPort(9090).withStartupTimeout(Duration.ofSeconds(120)));
        prometheus.start();

        var consulta = new ConsultaPrometheus(
                "http://" + prometheus.getHost() + ":" + prometheus.getMappedPort(9090), Duration.ofSeconds(5));
        var operacion =
                new IndicadoresDeOperacion(consulta, new ConsultasDeTrafico("http_server_requests_milliseconds"));
        List<Calculado> calculados = operacion.calcular(null, PeriodoDeTablero.dia(LocalDate.of(2026, 12, 8)));
        porCodigo = calculados.stream()
                .collect(Collectors.toMap(c -> c.indicador().codigo(), Calculado::indicador, (a, b) -> a));
    }

    @AfterAll
    static void apagar() {
        if (prometheus != null && prometheus.isRunning()) prometheus.stop();
    }

    @Test
    @DisplayName("correcto: el dia cerrado se publica con los conteos que Prometheus tiene, no con cero ni sin fuente")
    void losConteosSonLosDelDia() {
        assertThat(valor("SOLICITUDES_TOTALES")).isCloseTo(new BigDecimal("28800"), within(new BigDecimal("288")));
        assertThat(valor("SOLICITUDES_EXITOSAS")).isCloseTo(new BigDecimal("23040"), within(new BigDecimal("230")));
        assertThat(valor("SOLICITUDES_FALLIDAS_4XX")).isCloseTo(new BigDecimal("4320"), within(new BigDecimal("43")));
        assertThat(valor("SOLICITUDES_FALLIDAS_5XX")).isCloseTo(new BigDecimal("1440"), within(new BigDecimal("15")));
    }

    @Test
    @DisplayName("limite: la tasa de error es 5xx sobre el total (5 %) y las latencias salen del histograma del dia")
    void tasaYLatencias() {
        BigDecimal tasa = valor("TASA_ERROR");
        assertThat(tasa).as("tasa de error (PORCENTAJE: 5xx sobre total x 100)").isNotNull();
        assertThat(tasa.doubleValue()).isBetween(4.5, 5.5);
        // 70 % bajo 0,1 s: el p50 interpola 0,5/0,7 * 100 ms = 71,4 ms; p95 cae justo en el borde de 0,5 s; el p99
        // interpola dentro de (0,5 s, 1 s]: 900 ms.
        assertThat(valor("LATENCIA_P50").doubleValue()).isBetween(65.0, 78.0);
        assertThat(valor("LATENCIA_P95").doubleValue()).isBetween(450.0, 520.0);
        assertThat(valor("LATENCIA_P99").doubleValue()).isBetween(850.0, 950.0);
    }

    @Test
    @DisplayName("invalido: un dia sin datos en Prometheus es CERO real (la consulta corrio), no «sin fuente»")
    void unDiaSinDatosEsCeroReal() {
        var consulta = new ConsultaPrometheus(
                "http://" + prometheus.getHost() + ":" + prometheus.getMappedPort(9090), Duration.ofSeconds(5));
        var operacion =
                new IndicadoresDeOperacion(consulta, new ConsultasDeTrafico("http_server_requests_milliseconds"));
        Map<String, Indicador> vacio =
                operacion.calcular(null, PeriodoDeTablero.dia(LocalDate.of(2026, 11, 1))).stream()
                        .collect(Collectors.toMap(c -> c.indicador().codigo(), Calculado::indicador, (a, b) -> a));

        assertThat(vacio.get("SOLICITUDES_TOTALES").valor()).isEqualByComparingTo(BigDecimal.ZERO);
    }

    private static BigDecimal valor(String codigo) {
        Indicador i = porCodigo.get(codigo);
        assertThat(i).as("indicador %s", codigo).isNotNull();
        assertThat(i.valor()).as("valor de %s (sin fuente = null)", codigo).isNotNull();
        return i.valor();
    }

    /**
     * El guion del contenedor: genera con awk el OpenMetrics sintetico (un punto por minuto, contadores acumulados,
     * entre DESDE y HASTA), lo carga con promtool al TSDB y recien ahi arranca Prometheus. No se copian archivos al
     * contenedor para no sumar dependencias de Testcontainers al build.
     */
    private static String guion() {
        long minutos = Duration.between(DESDE, HASTA).toMinutes();
        String base = "service_name=\"pasanaku\",method=\"GET\",uri=\"/grupos\"".replace("\"", "\\\"");
        String awk = "BEGIN { print \"# TYPE http_server_requests_milliseconds histogram\";"
                + " split(\"100 500 1000 +Inf\", le, \" \"); split(\"14 19 20 20\", ac, \" \");"
                + " for (m = 0; m <= " + minutos + "; m++) { t = " + DESDE.getEpochSecond() + " + m * 60;"
                + " printf \"http_server_requests_milliseconds_count{" + base
                + ",status=\\\"200\\\"} %d %d\\n\", 16 * m, t;"
                + " printf \"http_server_requests_milliseconds_count{" + base
                + ",status=\\\"404\\\"} %d %d\\n\", 3 * m, t;"
                + " printf \"http_server_requests_milliseconds_count{" + base + ",status=\\\"500\\\"} %d %d\\n\", m, t;"
                + " for (i = 1; i <= 4; i++) printf \"http_server_requests_milliseconds_bucket{" + base
                + ",status=\\\"200\\\",le=\\\"%s\\\"} %d %d\\n\", le[i], ac[i] * m, t }"
                + " print \"# EOF\" }";
        return "awk '" + awk + "' > /tmp/trafico.om"
                + " && printf 'global:\\n  scrape_interval: 1h\\n' > /tmp/prometheus.yml"
                + " && promtool tsdb create-blocks-from openmetrics /tmp/trafico.om /prometheus"
                + " && exec /bin/prometheus --config.file=/tmp/prometheus.yml"
                + " --storage.tsdb.path=/prometheus --storage.tsdb.retention.time=3650d";
    }
}
