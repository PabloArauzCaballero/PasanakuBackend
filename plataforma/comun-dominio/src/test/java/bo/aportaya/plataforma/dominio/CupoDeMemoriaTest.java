package bo.aportaya.plataforma.dominio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.ArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Condicion 127 · muchas subidas a la vez no ocupan mas memoria que el cupo. */
class CupoDeMemoriaTest {

    private static final int MB = 1024 * 1024;

    @Test
    @DisplayName("40 archivos a la vez: lo que hay en memoria nunca pasa del cupo, y todos terminan")
    void muchosALaVez() throws Exception {
        var cupo = new CupoDeMemoria(24L * MB, Duration.ofSeconds(30));
        var enMemoria = new AtomicLong();
        var maximo = new AtomicLong();
        var largada = new CountDownLatch(1);
        var subidas = new ArrayList<Future<Integer>>();
        try (var hilos = Executors.newVirtualThreadPerTaskExecutor()) {
            for (int i = 0; i < 40; i++) {
                subidas.add(hilos.submit(() -> {
                    largada.await();
                    return cupo.con(2 * MB, () -> {
                        byte[] datos = new byte[2 * MB];
                        maximo.accumulateAndGet(
                                enMemoria.addAndGet((long) datos.length * CupoDeMemoria.COPIAS), Math::max);
                        Thread.yield();
                        enMemoria.addAndGet(-(long) datos.length * CupoDeMemoria.COPIAS);
                        return datos.length;
                    });
                }));
            }
            largada.countDown();
            for (var s : subidas) {
                assertThat(s.get()).isEqualTo(2 * MB);
            }
        }
        assertThat(maximo.get()).isPositive().isLessThanOrEqualTo(24L * MB);
    }

    @Test
    @DisplayName("limite: lo que se recibe no espera, y muchos archivos chicos tambien ocupan un lugar minimo")
    void recepcionSinEspera() {
        var recibiendo = new CupoDeMemoria(4L * MB, Duration.ZERO, 1, MB);
        var tomados = new ArrayList<CupoDeMemoria.Lugar>();
        assertThatThrownBy(() -> {
                    while (true) {
                        tomados.add(recibiendo.tomar(1));
                    }
                })
                .isInstanceOf(ServicioNoDisponible.class);
        assertThat(tomados).hasSizeBetween(3, 4);
        tomados.forEach(CupoDeMemoria.Lugar::close);
        try (var entero = recibiendo.tomar(100L * MB)) {
            assertThatThrownBy(() -> recibiendo.tomar(1)).isInstanceOf(ServicioNoDisponible.class);
            assertThat(entero).isNotNull();
        }
        assertThat(CupoDeMemoria.deRecepcion().con(10L * MB, () -> "entra")).isEqualTo("entra");
    }

    @Test
    @DisplayName("sin lugar: 503 reintentable y el archivo no se lee")
    void sinLugar() throws Exception {
        var cupo = new CupoDeMemoria(4L * MB, Duration.ofMillis(50));
        var leidos = new AtomicInteger();
        var adentro = new CountDownLatch(1);
        var salir = new CountDownLatch(1);
        try (var hilos = Executors.newVirtualThreadPerTaskExecutor()) {
            var primero = hilos.submit(() -> cupo.con(-1, () -> {
                adentro.countDown();
                esperar(salir);
                return "listo";
            }));
            adentro.await();
            assertThatThrownBy(() -> cupo.con(1, leidos::incrementAndGet))
                    .isInstanceOfSatisfying(ServicioNoDisponible.class, e -> {
                        assertThat(e.codigo().toString()).isEqualTo("AP-CU00-05");
                        assertThat(e.reintentarEnSegundos()).isPositive();
                    });
            assertThat(leidos).hasValue(0);
            salir.countDown();
            assertThat(primero.get()).isEqualTo("listo");
        }
        assertThat(cupo.con(1, leidos::incrementAndGet)).isEqualTo(1);
    }

    @Test
    @DisplayName("el que pide mas que el total entra solo, y un fallo devuelve el lugar")
    void devuelveElLugar() {
        var cupo = new CupoDeMemoria(1024, Duration.ofMillis(50));
        for (int i = 0; i < 3; i++) {
            assertThatThrownBy(() -> cupo.con(Long.MAX_VALUE, () -> {
                        throw new IllegalStateException("se corto");
                    }))
                    .hasMessage("se corto");
        }
        assertThat(cupo.con(50L * MB, () -> "entro")).isEqualTo("entro");
    }

    @Test
    @DisplayName("mirar el peso no lee el archivo")
    void elPesoNoLee() {
        var lecturas = new AtomicInteger();
        var archivo = new ArchivoPorLeer(10, () -> {
            lecturas.incrementAndGet();
            return new byte[10];
        });
        assertThat(archivo.vacio()).isFalse();
        assertThat(archivo.pesaMasDe(10)).isFalse();
        assertThat(archivo.pesaMasDe(9)).isTrue();
        assertThat(lecturas).hasValue(0);
        assertThat(archivo.<Integer>leer(b -> b.length)).isEqualTo(10);
        assertThat(lecturas).hasValue(1);
        assertThat(ArchivoPorLeer.de(null).vacio()).isTrue();
        assertThatThrownBy(() -> new ArchivoPorLeer(-1, () -> null)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName(
            "si armar lo que se entrega falla, tambien con un Error, el lugar vuelve; si sale bien, lo cierra quien lo recibe")
    void alEntregar() throws Exception {
        var cupo = new CupoDeMemoria(10L * MB, Duration.ZERO);
        assertThatThrownBy(() -> cupo.paraEntregar(10L * MB, lugar -> {
                    throw new OutOfMemoryError("de ensayo");
                }))
                .isInstanceOf(OutOfMemoryError.class);
        CupoDeMemoria.Lugar entregado = cupo.paraEntregar(10L * MB, lugar -> lugar); // entra: el anterior volvio
        assertThatThrownBy(() -> cupo.tomar(10L * MB)).isInstanceOf(ServicioNoDisponible.class); // sigue tomado
        entregado.close();
        cupo.tomar(10L * MB).close();
    }

    private static void esperar(CountDownLatch senal) {
        try {
            senal.await();
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
    }
}
