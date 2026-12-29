package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.pruebas.Espera;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Condicion 125 · el freno y una salida a la vez: gana uno de los dos, y nunca queda a medias. */
class SalidasFrenadasConcurrenciaRepositorioTest extends BaseDeSalidasFrenadas {

    @Test
    @DisplayName("concurrencia: una salida que espero el candado mientras se aplicaba el freno ya lo ve")
    void esperaYLoVe() throws Exception {
        UUID otra = otraBilletera();
        assertThat(mientras(
                        () -> aplicar(a.usuario(), false, AYER),
                        () -> transferir(a.usuario(), a.billetera(), otra, "100.00")))
                .isEqualTo("AP-CU12-03");
        assertThat(saldo()).isEqualTo("1000.00");
    }

    @Test
    @DisplayName(
            "concurrencia: el freno llega mientras un retiro autorizado se despacha; gana uno, y nunca queda a medias")
    void frenoContraDespacho() throws Exception {
        UUID frenada = pedirRetiro("100.00");
        assertThat(mientras(() -> aplicar(a.usuario(), false, AYER), () -> despachar(frenada)))
                .isEqualTo("AP-CU11-22");
        assertThat(estadoDe(frenada)).isEqualTo("AUTORIZADA");

        aplicar(a.usuario(), true, AYER.plusHours(1));
        // Al reves: el despacho llego primero. Ese retiro sale y se cierra; el freno espera y vale para el siguiente.
        assertThat(mientras(() -> despachar(frenada), () -> aplicar(a.usuario(), false, AYER.plusHours(2))))
                .isEqualTo("hecho");
        assertThat(estadoDe(frenada)).isEqualTo("EN_PROCESO");
        assertThat(rechazo(() -> pedirRetiro("100.00")).codigo().valor()).isEqualTo("AP-CU11-22");
        transaccion.execute(t -> retiroCU.confirmarPago(frenada, contextoDe(a.usuario())));
        assertThat(estadoDe(frenada)).isEqualTo("PAGADA");
        assertThat(saldo()).isEqualTo("900.00");
    }

    /** {@code primero} hace lo suyo y no confirma hasta que {@code segundo} esta esperando su candado. */
    private static String mientras(Supplier<?> primero, Supplier<?> segundo) throws Exception {
        var hecho = new CountDownLatch(1);
        var seguir = new CountDownLatch(1);
        try (var hilos = Executors.newFixedThreadPool(2)) {
            var uno = hilos.submit(() -> transaccion.execute(t -> {
                primero.get();
                hecho.countDown();
                try {
                    return seguir.await(30, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return false;
                }
            }));
            assertThat(hecho.await(30, TimeUnit.SECONDS)).isTrue();
            var otro = hilos.submit(() -> {
                try {
                    segundo.get();
                    return "hecho";
                } catch (ErrorDeNegocio e) {
                    return e.codigo().valor();
                }
            });
            Espera.hasta(
                    Duration.ofSeconds(20),
                    Duration.ofMillis(50),
                    "el segundo espera el candado",
                    () -> dslFixtura
                                    .fetchOne("SELECT count(*)::int FROM pg_locks WHERE NOT granted")
                                    .get(0, Integer.class)
                            > 0);
            seguir.countDown();
            assertThat(uno.get()).isTrue();
            return otro.get();
        }
    }
}
