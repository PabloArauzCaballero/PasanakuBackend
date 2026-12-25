package bo.aportaya.entregas;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** El banco no espera entre un aviso y otro: dos del mismo pago pueden procesarse a la vez en dos replicas. */
class CU28DevolucionConcurrenciaTest extends EscenarioDeDevolucion {

    @Test
    @DisplayName("concurrencia: dos devoluciones iguales a la vez dejan una sola reversa")
    void dosDevoluciones() throws Exception {
        Caso c = caso(true, true);
        UUID orden = emitida(c);
        pago(orden, "PAGO-C1");

        aLaVez(
                orden,
                () -> devolucion(orden, "DEV-C1", "CUENTA_CERRADA", "6000.00"),
                () -> devolucion(orden, "DEV-C1", "CUENTA_CERRADA", "6000.00"));

        assertThat(estadoDeLaEntrega(c)).isEqualTo("AUTORIZADA");
        assertThat(eventos("entregas.entrega_reversada")).isEqualTo(1);
        assertThat(eventos("entregas.desembolso_devuelto")).isEqualTo(1);
        assertThat(incidencias(c)).isZero();
    }

    @Test
    @DisplayName("concurrencia: la confirmación y la devolución a la vez terminan en devuelta, con el libro en cero")
    void confirmacionYDevolucion() throws Exception {
        Caso c = caso(true, true);
        UUID orden = emitida(c);

        aLaVez(orden, () -> pago(orden, "PAGO-C2"), () -> devolucion(orden, "DEV-C2", "CUENTA_CERRADA", "6000.00"));

        assertThat(estadoDeLaOrden(orden)).isEqualTo("DEVUELTA_POR_BANCO");
        assertThat(estadoDeLaEntrega(c)).isEqualTo("AUTORIZADA");
        assertThat(eventos("entregas.entrega_reversada")).isEqualTo(eventos("entregas.desembolso_acreditado"));
        assertThat(eventos("entregas.desembolso_devuelto")).isEqualTo(1);
    }

    /** Con la orden tomada por la prueba, los dos quedan esperando el mismo candado; al soltarla corren uno detras del otro. */
    private void aLaVez(UUID orden, Runnable uno, Runnable otro) throws Exception {
        var tomada = new CountDownLatch(1);
        var soltar = new CountDownLatch(1);
        var llave = CompletableFuture.runAsync(() -> dslFixtura.transaction(t -> {
            t.dsl().execute("SELECT 1 FROM entregas.orden_desembolso WHERE id = ? FOR UPDATE", orden);
            tomada.countDown();
            assertThat(soltar.await(60, TimeUnit.SECONDS)).isTrue();
        }));
        assertThat(tomada.await(30, TimeUnit.SECONDS)).isTrue();
        var tareas = List.of(CompletableFuture.runAsync(uno), CompletableFuture.runAsync(otro));
        long limite = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
        while (contar(
                        "SELECT count(*)::int FROM pg_stat_activity WHERE wait_event_type = 'Lock' AND query ILIKE '%orden_desembolso%'")
                < 2) {
            assertThat(System.nanoTime())
                    .as("los dos tienen que quedar esperando")
                    .isLessThan(limite);
            Thread.onSpinWait();
        }
        soltar.countDown();
        llave.get(30, TimeUnit.SECONDS);
        for (var tarea : tareas) {
            tarea.get(30, TimeUnit.SECONDS);
        }
    }
}
