package bo.aportaya.auditoria.aplicacion;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * El nombre y la unidad de la metrica HTTP son los que el Collector real entrega a Prometheus
 * ({@code http_server_requests_milliseconds_*}, verificado el 2026-12-10 con Collector y Prometheus reales): con
 * {@code _seconds} el tablero de sistemas salia vacio, y escalar por 1000 daba un p95 mil veces mayor.
 */
class ConsultasDeTraficoTest {

    private final ConsultasDeTrafico consultas = new ConsultasDeTrafico("http_server_requests_milliseconds");

    @Test
    @DisplayName("Correcto: cuenta solicitudes por ruta sobre la metrica en milisegundos y sin actuator")
    void solicitudesPorRuta() {
        assertThat(consultas.solicitudesPorRuta("24h", null))
                .isEqualTo("sum by (service_name, method, uri) (increase(http_server_requests_milliseconds_count"
                        + "{uri!~\"/actuator.*\"}[24h]))");
    }

    @Test
    @DisplayName("Limite: el p95 sale ya en milisegundos, sin multiplicar por 1000")
    void percentilSinEscalar() {
        assertThat(consultas.p95PorRutaMs("24h")).doesNotContain("* 1000").contains("_milliseconds_bucket");
        assertThat(consultas.percentilMs("0.95", "1h")).doesNotContain("* 1000");
    }

    @Test
    @DisplayName(
            "Invalido: un filtro de estados 5xx entra como expresion regular entre comillas, no se interpola suelto")
    void filtroDeEstados() {
        assertThat(consultas.solicitudes("1h", "5.."))
                .contains("status=~\"5..\"")
                .startsWith("sum(increase(http_server_requests_milliseconds_count");
    }
}
