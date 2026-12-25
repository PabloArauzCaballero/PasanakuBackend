package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.List;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * CU-41 · donde empieza la ventana siguiente: en la operacion posterior a la que alcanzo el umbral, por la secuencia del
 * libro. Con el rol de base {@code svc_nucleo_financiero} y por el camino real del libro.
 */
class CU41VentanaSiguienteTest extends EscenarioDelUmbral {

    private static final ZoneId LA_PAZ = ZoneId.of("America/La_Paz");

    @ParameterizedTest(name = "{0}: {1} y despues {2} → registros {3}")
    @DisplayName("la ventana siguiente empieza en la operacion posterior a la que alcanzo el umbral, el mismo dia")
    @CsvSource({
        "RECARGA,           1000.00, 5000.00, 2",
        "RECARGA,           1000.00, 400.00,  1",
        "RECARGA,           1000.00, 999.99,  1",
        "RECARGA,           1000.00, 1000.00, 2",
        "RETIRO,            1000.00, 5000.00, 2",
        "TRANSFERENCIA_P2P, 1000.00, 1200.00, 2",
        "APORTE_A_GRUPO,    1000.00, 400.00,  1"
    })
    void mismoDia(String tipo, String primera, String segunda, int registros) {
        sembrarSaldo(tipo);
        // El mismo instante para las dos: las distingue la secuencia del libro.
        OffsetDateTime instante = OffsetDateTime.now();
        operar(tipo, primera, instante);
        operar(tipo, segunda, instante);
        assertThat(acumuladosRegistrados()).isEqualTo(registros);
    }

    @Test
    @DisplayName("ninguna queda sin contar y ninguna cuenta dos veces: cada registro suma lo suyo")
    void cadaUnaEnUnaSolaVentana() {
        for (String monto : List.of("600.00", "400.00", "700.00", "299.99", "0.01", "900.00")) {
            operar("RECARGA", monto);
        }
        // 600+400 · 700+299,99+0,01 · 900 sigue abierta.
        assertThat(dslFixtura
                        .fetch(
                                """
                                SELECT monto_acumulado_ventana FROM cumplimiento.registro_operacion_relevante
                                 WHERE usuario_id = ? AND es_acumulada ORDER BY registrada_en
                                """,
                                persona)
                        .getValues(0, BigDecimal.class))
                .containsExactly(new BigDecimal("1000.00"), new BigDecimal("1000.00"));
        operar("RECARGA", "100.00");
        assertThat(acumuladosRegistrados()).isEqualTo(3);
    }

    @Test
    @DisplayName("una operacion con fecha anterior que se confirma despues entra en la ventana siguiente")
    void confirmadaDespuesConFechaAnterior() {
        operar("RECARGA", "1000.00");
        operar("RECARGA", "600.00", OffsetDateTime.now().minusMinutes(1));
        assertThat(acumuladosRegistrados()).isEqualTo(1);
        operar("RECARGA", "400.00");
        assertThat(acumuladosRegistrados()).isEqualTo(2);
    }

    @Test
    @DisplayName(
            "una operacion con fecha de ayer se mide por si sola y suma con la siguiente, aunque hoy ya haya un registro")
    void fechaAnteriorAlUltimoRegistro() {
        OffsetDateTime ayer = OffsetDateTime.now().minusDays(1);
        operar("RECARGA", "1000.00");
        operar("RECARGA", "5000.00", ayer);
        assertThat(acumuladosRegistrados()).isEqualTo(2);
        operar("RECARGA", "600.00", ayer);
        operar("RECARGA", "400.00");
        assertThat(acumuladosRegistrados()).isEqualTo(3);
    }

    @Test
    @DisplayName("el dia y el mes que se informan son los de La Paz, tambien cerca de la medianoche")
    void diaDeLaPaz() {
        // Las 22:00 del ultimo dia del mes pasado en La Paz: en otra zona ya es el mes siguiente.
        LocalDate dia = LocalDate.now(LA_PAZ).withDayOfMonth(1).minusDays(1);
        operar("RECARGA", "1000.00", dia.atTime(22, 0).atZone(LA_PAZ).toOffsetDateTime());
        var registro = dslFixtura.fetchOne(
                """
                SELECT ventana_desde, ventana_hasta, periodo_remision FROM cumplimiento.registro_operacion_relevante
                 WHERE usuario_id = ? AND es_acumulada
                """,
                persona);
        assertThat(registro.get("ventana_hasta", LocalDate.class)).isEqualTo(dia);
        assertThat(registro.get("periodo_remision", String.class))
                .isEqualTo(YearMonth.from(dia).toString());
    }

    @ParameterizedTest(name = "{0} de {1} a la vez → {2} registros")
    @DisplayName("concurrencia: varias a la vez, ninguna queda sin contar")
    @CsvSource({"4, 5000.00, 4, 25", "10, 250.00, 2, 10"})
    void variasALaVez(int cuantas, String monto, int registros, int vueltas) throws Exception {
        for (int vuelta = 0; vuelta < vueltas; vuelta++) {
            persona();
            var barrera = new CyclicBarrier(cuantas);
            try (var hilos = Executors.newFixedThreadPool(cuantas)) {
                var tareas = java.util.stream.IntStream.range(0, cuantas)
                        .mapToObj(i -> hilos.submit(() -> {
                            barrera.await();
                            return operar("RECARGA", monto);
                        }))
                        .toList();
                for (var tarea : tareas) {
                    assertThat(tarea.get()).isNotNull();
                }
            }
            assertThat(acumuladosRegistrados()).as("vuelta %d", vuelta).isEqualTo(registros);
        }
    }

    @Test
    @DisplayName(
            "concurrencia: despues de alcanzarlo, dos a la vez que juntas lo alcanzan de nuevo dejan un registro mas")
    void dosALaVezEnLaVentanaSiguiente() throws Exception {
        operar("RECARGA", "1000.00");
        var barrera = new CyclicBarrier(2);
        try (var hilos = Executors.newFixedThreadPool(2)) {
            var tareas = List.of("600.00", "600.00").stream()
                    .map(monto -> hilos.submit(() -> {
                        barrera.await();
                        return operar("RECARGA", monto);
                    }))
                    .toList();
            for (var tarea : tareas) {
                assertThat(tarea.get()).isNotNull();
            }
        }
        assertThat(acumuladosRegistrados()).isEqualTo(2);
    }
}
