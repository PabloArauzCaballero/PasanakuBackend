package bo.aportaya.identidad.dominio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.identidad.dominio.TurnosDeCalculo.Quien;
import bo.aportaya.plataforma.dominio.ServicioNoDisponible;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class TurnosDeCalculoTest {

    private final ExecutorService hilos = Executors.newFixedThreadPool(80);
    private final CountDownLatch soltar = new CountDownLatch(1);

    @AfterEach
    void cerrar() {
        soltar.countDown();
        hilos.shutdownNow();
    }

    private static TurnosDeCalculo turnos(int simultaneos, int cola, long esperaMs) {
        return new TurnosDeCalculo(simultaneos, 1, cola, Duration.ofMillis(esperaMs));
    }

    /** Ocupa {@code cuantos} turnos comunes hasta que la prueba los suelte. */
    private void ocupar(TurnosDeCalculo turnos, int cuantos) throws InterruptedException {
        CountDownLatch dentro = new CountDownLatch(cuantos);
        for (int i = 0; i < cuantos; i++) {
            hilos.submit(() -> turnos.calcular(() -> {
                dentro.countDown();
                esperarQueSuelten();
                return null;
            }));
        }
        dentro.await();
    }

    private void esperarQueSuelten() {
        try {
            soltar.await();
        } catch (InterruptedException fin) {
            Thread.currentThread().interrupt();
        }
    }

    @Test
    @DisplayName(
            "concurrencia: con 60 a la vez, personas y servicios, nunca se calculan mas claves que el tope y todas terminan")
    void nuncaMasQueElTope() throws Exception {
        TurnosDeCalculo turnos = turnos(4, 60, 20_000);
        AtomicInteger ahora = new AtomicInteger();
        AtomicInteger maximo = new AtomicInteger();
        List<Callable<Boolean>> pedidos = new ArrayList<>();
        for (int i = 0; i < 60; i++) {
            Quien quien = i % 6 == 0 ? Quien.SERVICIO : Quien.PERSONA;
            int cuantos = quien == Quien.PERSONA && i % 5 == 1 ? 2 : 1;
            Callable<Boolean> calculo = () -> turnos.calcular(() -> {
                maximo.accumulateAndGet(ahora.incrementAndGet(), Math::max);
                java.util.concurrent.locks.LockSupport.parkNanos(5_000_000);
                ahora.decrementAndGet();
                return true;
            });
            pedidos.add(() -> turnos.con(quien, cuantos, () -> llamar(calculo) && llamar(calculo)));
        }
        for (Future<Boolean> hecho : hilos.invokeAll(pedidos)) {
            assertThat(hecho.get()).isTrue();
        }
        assertThat(maximo.get()).isBetween(2, 4);
    }

    private static boolean llamar(Callable<Boolean> calculo) {
        try {
            return calculo.call();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    @Test
    @DisplayName("rechaza: sin turno, pasada la espera contesta «proba de nuevo» y no llega a mirar la clave")
    void sinTurno() throws Exception {
        TurnosDeCalculo turnos = turnos(3, 10, 50);
        ocupar(turnos, 2);
        AtomicInteger miradas = new AtomicInteger();
        assertThatThrownBy(() -> turnos.con(Quien.PERSONA, 1, miradas::incrementAndGet))
                .isInstanceOfSatisfying(ServicioNoDisponible.class, e -> {
                    assertThat(e.codigo().valor()).isEqualTo("AP-CU04-16");
                    assertThat(e.reintentarEnSegundos()).isPositive();
                });
        assertThatThrownBy(() -> turnos.calcular(miradas::incrementAndGet)).isInstanceOf(ServicioNoDisponible.class);
        assertThat(miradas).hasValue(0);
    }

    @Test
    @DisplayName("limite: con las personas llenando todo, una cuenta de servicio calcula igual")
    void elReservado() throws Exception {
        TurnosDeCalculo turnos = turnos(3, 10, 50);
        ocupar(turnos, 2);
        assertThat(turnos.con(Quien.SERVICIO, 1, () -> turnos.calcular(() -> "entra")))
                .isEqualTo("entra");
    }

    @Test
    @DisplayName("concurrencia: con dos turnos libres, dos que llegan a la vez entran, aunque la cola sea de uno")
    void conLugarLibreNoSeHaceCola() throws Exception {
        for (int vuelta = 0; vuelta < 20_000; vuelta++) {
            TurnosDeCalculo turnos = turnos(3, 1, 60_000);
            var aLaVez = new java.util.concurrent.CyclicBarrier(2);
            Callable<Boolean> pedido = () -> {
                aLaVez.await();
                return turnos.calcular(() -> true);
            };
            for (Future<Boolean> hecho : hilos.invokeAll(List.of(pedido, pedido))) {
                assertThat(hecho.get()).isTrue();
            }
        }
    }

    @Test
    @DisplayName("limite: con la cola llena el siguiente no espera")
    void laColaTieneFin() throws Exception {
        TurnosDeCalculo turnos = turnos(3, 1, 60_000);
        ocupar(turnos, 2);
        Thread enCola = new Thread(() -> turnos.calcular(() -> null));
        enCola.start();
        while (enCola.getState() != Thread.State.TIMED_WAITING) {
            Thread.onSpinWait();
        }
        long antes = System.nanoTime();
        assertThatThrownBy(() -> turnos.calcular(() -> null)).isInstanceOf(ServicioNoDisponible.class);
        assertThat(Duration.ofNanos(System.nanoTime() - antes)).isLessThan(Duration.ofSeconds(5));
        soltar.countDown();
        enCola.join();
    }

    @Test
    @DisplayName(
            "limite: el turno dura todo el caso de uso, adentro no se vuelve a pedir, y un fallo tambien lo suelta")
    void seSuelta() throws Exception {
        TurnosDeCalculo turnos = turnos(3, 5, 50);
        turnos.con(Quien.PERSONA, 2, () -> {
            assertThat(turnos.calcular(() -> true)).isTrue();
            assertThatThrownBy(() -> llamar(() ->
                            hilos.submit(() -> turnos.calcular(() -> true)).get()))
                    .hasRootCauseInstanceOf(ServicioNoDisponible.class);
            return null;
        });
        for (int i = 0; i < 5; i++) {
            assertThatThrownBy(() -> turnos.con(
                            Quien.PERSONA,
                            1,
                            () -> turnos.calcular(() -> {
                                throw new IllegalArgumentException("fallo del calculo");
                            })))
                    .isInstanceOf(IllegalArgumentException.class);
        }
        assertThat(turnos.calcular(() -> "libre")).isEqualTo("libre");
    }

    @Test
    @DisplayName(
            "concurrencia: con menos turnos que conexiones, operaciones que piden dos y tres conexiones terminan todas")
    void nadieSeTraba() throws Exception {
        TurnosDeCalculo turnos = turnos(4, 60, 20_000);
        var conexiones = new java.util.concurrent.Semaphore(5, true);
        List<Callable<Boolean>> pedidos = new ArrayList<>();
        for (int i = 0; i < 60; i++) {
            int deMas = i % 3 == 0 ? 2 : 1;
            pedidos.add(() -> turnos.con(quien(deMas), deMas, () -> anidar(conexiones, deMas + 1)));
        }
        for (Future<Boolean> hecho : hilos.invokeAll(pedidos)) {
            assertThat(hecho.get()).isTrue();
        }
    }

    private static Quien quien(int deMas) {
        return deMas == 1 ? Quien.SERVICIO : Quien.PERSONA;
    }

    /** Toma una conexion y, sin soltarla, la siguiente: como una transaccion dentro de otra. */
    private static boolean anidar(java.util.concurrent.Semaphore conexiones, int cuantas) {
        if (cuantas == 0) {
            return true;
        }
        try {
            if (!conexiones.tryAcquire(10, java.util.concurrent.TimeUnit.SECONDS)) {
                return false;
            }
            try {
                Thread.sleep(2);
                return anidar(conexiones, cuantas - 1);
            } finally {
                conexiones.release();
            }
        } catch (InterruptedException fin) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    @Test
    @DisplayName("invalido: sin turnos reservados, o con todos reservados, no arranca")
    void noArranca() {
        assertThatThrownBy(() -> new TurnosDeCalculo(4, 0, 1, Duration.ofSeconds(1)))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new TurnosDeCalculo(2, 1, 1, Duration.ofSeconds(1)))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new TurnosDeCalculo(4, 1, 1, Duration.ZERO)).isInstanceOf(IllegalStateException.class);
    }
}
