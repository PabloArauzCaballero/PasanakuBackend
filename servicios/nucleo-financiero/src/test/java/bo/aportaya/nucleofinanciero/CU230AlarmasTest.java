package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import org.jooq.DSLContext;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** ALR-73 y ALR-74: cuando suenan y cuando no, con el detector de reglas.yml y el rol que lo consulta. */
class CU230AlarmasTest extends BaseDelControlContable {

    private static final String ALR_73 = "SELECT casos_sin_cerrar FROM aportes.fn_ops_control_contable()";

    private static final String ALR_74 =
            """
            SELECT CASE WHEN max(ultima_corrida) >= now() - make_interval(hours => 26) THEN 0 ELSE 1 END
              FROM aportes.fn_ops_control_contable()
            """;

    private static int detector(DSLContext d, String sql) {
        d.execute("SET LOCAL ROLE rol_alarmas");
        int cuantos = d.fetchSingle(sql).get(0, Integer.class);
        d.execute("RESET ROLE");
        return cuantos;
    }

    /** Sin los controles ni los casos que hayan dejado otras pruebas; todo se deshace al final. */
    private static void sinHistoria(DSLContext d) {
        d.execute("SET LOCAL session_replication_role = replica");
        d.execute("DELETE FROM nucleo_financiero.caso_contable");
        d.execute("DELETE FROM nucleo_financiero.control_contable");
        d.execute("SET LOCAL session_replication_role = origin");
    }

    @Test
    @DisplayName("cuadre: ALR-73 no suena con la primera diferencia y suena cuando la segunda corrida la confirma")
    void diferencia() {
        coincidiendo(d -> {
            sinHistoria(d);
            asiento(d, "1.1.01", "2.1.01", "0.01");

            correr(d, PRIMERA);
            assertThat(detector(d, ALR_73)).as("no suena").isZero();

            correr(d, SEGUNDA);
            assertThat(detector(d, ALR_73)).as("suena").isPositive();
        });
    }

    @Test
    @DisplayName(
            "cuadre, limite: ALR-74 suena si nunca corrio o la ultima tiene mas de 26 horas, y calla si corrio hoy")
    void controlDetenido() {
        coincidiendo(d -> {
            sinHistoria(d);
            assertThat(detector(d, ALR_74)).as("nunca corrio").isOne();

            correr(d, Instant.now().minus(Duration.ofHours(27)));
            assertThat(detector(d, ALR_74)).as("vieja").isOne();

            correr(d, Instant.now().minus(Duration.ofHours(25)));
            assertThat(detector(d, ALR_74)).as("dentro del plazo").isZero();
        });
    }
}
