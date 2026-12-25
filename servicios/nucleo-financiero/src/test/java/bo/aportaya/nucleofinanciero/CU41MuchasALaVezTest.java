package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-41 y CU-42 · ocho operaciones de la misma persona a la vez, de los cuatro tipos y cada una en su propia conexion:
 * ninguna falla por esperar, ninguna queda sin contar y ninguna cuenta dos veces.
 */
class CU41MuchasALaVezTest extends EscenarioDelUmbral {

    // En la evidencia de E18 se corrio con 200; aca 50, para no acercarse al tope de tiempo de una prueba en CI.
    private static final int VUELTAS = 50;
    private static final List<String> TIPOS = List.of(
            "RECARGA",
            "RETIRO",
            "TRANSFERENCIA_P2P",
            "APORTE_A_GRUPO",
            "RECARGA",
            "RETIRO",
            "TRANSFERENCIA_P2P",
            "APORTE_A_GRUPO");

    @Test
    @DisplayName("concurrencia: ocho a la vez de tipos mezclados, cincuenta vueltas, los registros exactos en todas")
    void ochoMezcladas() throws Exception {
        try (var hilos = Executors.newFixedThreadPool(TIPOS.size())) {
            for (int vuelta = 0; vuelta < VUELTAS; vuelta++) {
                persona();
                for (int i = 0; i < 3; i++) {
                    mover("DEVOLUCION", custodiaUsd, suya, "1200.00", OffsetDateTime.now());
                }
                BigDecimal antes = saldo();
                var barrera = new CyclicBarrier(TIPOS.size());
                var tareas = TIPOS.stream()
                        .map(tipo -> hilos.submit(() -> {
                            barrera.await();
                            return operar(tipo, "500.00");
                        }))
                        .toList();
                for (var tarea : tareas) {
                    assertThat(tarea.get()).as("ninguna falla").isNotNull();
                }
                assertThat(saldo()).isEqualByComparingTo(antes.subtract(new BigDecimal("2000.00")));
                // Dos cargas, dos retiros y cuatro transferencias de 500: 1 + 1 + 2 registros de 1.000,00 exactos.
                assertThat(dslFixtura
                                .fetch(
                                        """
                                        SELECT concepto_operacion || ' ' || monto_acumulado_ventana
                                          FROM cumplimiento.registro_operacion_relevante
                                         WHERE usuario_id = ? AND es_acumulada ORDER BY 1
                                        """,
                                        persona)
                                .getValues(0, String.class))
                        .as("vuelta %d", vuelta)
                        .containsExactly(
                                "CARGA_BILLETERA 1000.00",
                                "RETIRO_BILLETERA 1000.00",
                                "TRANSFERENCIA_BILLETERA 1000.00",
                                "TRANSFERENCIA_BILLETERA 1000.00");
            }
        }
        assertThat(contar("SELECT count(*)::int FROM aportes.fn_uif_pendientes()"))
                .isZero();
    }
}
