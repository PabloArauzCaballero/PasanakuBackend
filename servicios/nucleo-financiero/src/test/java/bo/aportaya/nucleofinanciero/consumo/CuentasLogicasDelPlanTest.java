package bo.aportaya.nucleofinanciero.consumo;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * El mapeo de cuentas logicas contra el plan de cuentas que se siembra. La base rechaza un asiento sobre una cuenta que
 * no existe o que es un titulo, y eso solo se ve al llegar el primer evento: el ingreso por comisiones apuntaba a
 * {@code 4.1}, un titulo, y ninguna comision habria entrado al mayor (2026-12-10).
 */
class CuentasLogicasDelPlanTest {

    private static final Path RAIZ = Path.of("..", "..");
    private static final Pattern MAPEO = Pattern.compile("\\$\\{CUENTA_LOGICA_([A-Z_]+)_(BOB|USD):([0-9.]+)}");
    private static final Pattern FILA =
            Pattern.compile("\\('([0-9.]+)', '[^']*', '[A-Z]+', '[A-Z]+',.*?, \\d+, (TRUE|FALSE), ");

    private static String leer(Path archivo) throws IOException {
        return Files.readString(archivo, StandardCharsets.UTF_8);
    }

    /** Codigo -> si admite movimientos, de la semilla del plan. */
    private static Map<String, Boolean> plan() throws IOException {
        Map<String, Boolean> cuentas = new HashMap<>();
        Matcher m = FILA.matcher(leer(RAIZ.resolve("sql/60_semillas/01-plan-de-cuentas.sql")));
        while (m.find()) {
            cuentas.put(m.group(1), "TRUE".equals(m.group(2)));
        }
        return cuentas;
    }

    private static List<String> defectos(String configuracion, Map<String, Boolean> plan) {
        List<String> malas = new ArrayList<>();
        Matcher m = MAPEO.matcher(configuracion);
        while (m.find()) {
            Boolean admite = plan.get(m.group(3));
            if (admite == null) {
                malas.add(m.group(1) + " -> " + m.group(3) + " no existe en el plan");
            } else if (!admite) {
                malas.add(m.group(1) + " -> " + m.group(3) + " es un titulo, no admite movimientos");
            }
        }
        return malas;
    }

    @Test
    @DisplayName("correcto · toda cuenta logica con codigo apunta a una cuenta de movimiento del plan sembrado")
    void todasExistenYAdmitenMovimientos() throws IOException {
        String configuracion = leer(Path.of("src/main/resources/application.yml"));

        assertThat(MAPEO.matcher(configuracion).results().count())
                .as("el patron encuentra el mapeo")
                .isGreaterThan(5);
        assertThat(defectos(configuracion, plan())).isEmpty();
    }

    /**
     * Una cuenta contable es de una sola moneda (R-CTB-10), y la custodia se controla por codigo: 1.1.01, 1.1.02 y las 2.x son de
     * bolivianos. El dia que haya cuentas en dolares tendran otro codigo y ni el tablero (IndicadoresDeTesoreria) ni la alarma las
     * miraran. Si esto falla, sumalas alla antes de tocar esta prueba.
     */
    @Test
    @DisplayName("limite · ninguna cuenta del plan ni del mapeo es en dolares: el control de custodia no las veria")
    void sinCuentasEnDolares() throws IOException {
        assertThat(leer(RAIZ.resolve("sql/60_semillas/01-plan-de-cuentas.sql"))).doesNotContain("USD");
        assertThat(MAPEO.matcher(leer(Path.of("src/main/resources/application.yml")))
                        .results()
                        .filter(m -> "USD".equals(m.group(2)))
                        .map(m -> m.group(1) + " -> " + m.group(3)))
                .isEmpty();
    }

    @Test
    @DisplayName("invalido · un titulo y una cuenta inexistente se detectan")
    void detectaTituloEInexistente() throws IOException {
        assertThat(defectos("${CUENTA_LOGICA_A_BOB:4.1} ${CUENTA_LOGICA_B_BOB:9.1.01}", plan()))
                .hasSize(2);
    }
}
