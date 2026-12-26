package bo.aportaya.conversaciones.chat;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.conversaciones.aplicacion.chat.CU152Adjuntos;
import bo.aportaya.conversaciones.aplicacion.chat.CU152Adjuntos.ArchivoSubido;
import bo.aportaya.conversaciones.infraestructura.chat.RastroDeLecturas;
import java.lang.management.ManagementFactory;
import java.time.Duration;
import java.util.ArrayList;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.locks.LockSupport;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Condicion 127 · la memoria del proceso MEDIDA mientras se suben fotos de 10 MB a la vez contra el MinIO real. Se mira lo
 * que sigue en uso, recolectando antes de cada lectura.
 */
class CU152MemoriaMinioRealTest extends BaseDelChat {

    private static final int MB = 1024 * 1024;
    private static final int FOTOS = 40;

    @Test
    @DisplayName("concurrencia: 40 fotos de 10 MB a la vez se guardan todas y lo ocupado no pasa del cupo del proceso")
    void memoriaMedida() throws Exception {
        var chat = new CU152Adjuntos(
                tx,
                acceso,
                adjuntos,
                mensajes,
                new RastroDeLecturas(),
                limite,
                AlmacenDeEnsayo.proveedor(MinioDePrueba.adaptador()),
                10L * MB,
                5L * MB,
                Duration.ofMinutes(5),
                Duration.ofMinutes(5));
        long base = vivo();
        var ocupado = new AtomicLong();
        var midiendo = new AtomicBoolean(true);
        var medidor = Thread.ofPlatform().start(() -> {
            while (midiendo.get()) {
                ocupado.accumulateAndGet(vivo(), Math::max);
                LockSupport.parkNanos(Duration.ofMillis(150).toNanos()); // que las subidas avancen entre lecturas
            }
        });
        long inicio = System.nanoTime();
        try {
            subirTodasALaVez(chat);
        } finally {
            midiendo.set(false);
            medidor.join();
        }
        long total = Runtime.getRuntime().maxMemory();
        System.out.printf(
                "MEMORIA fotos=%d de 10 MB (%d MB en total) heap=%d MB cupo=%d MB base=%d MB maximo_ocupado=%d MB en %d ms%n",
                FOTOS,
                FOTOS * 10,
                total / MB,
                total / 3 / MB,
                base / MB,
                ocupado.get() / MB,
                (System.nanoTime() - inicio) / 1_000_000);
        assertThat(ocupado.get() - base).isPositive().isLessThanOrEqualTo(total / 3);
    }

    /** Lo que sigue en uso: recolecta entero antes de mirar. */
    private static long vivo() {
        System.gc();
        return ManagementFactory.getMemoryMXBean().getHeapMemoryUsage().getUsed();
    }

    private void subirTodasALaVez(CU152Adjuntos chat) throws Exception {
        var largada = new CountDownLatch(1);
        var subidas = new ArrayList<Future<Long>>();
        try (var hilos = Executors.newFixedThreadPool(FOTOS)) {
            for (int p = 0; p < FOTOS / 5; p++) {
                UUID persona = usuario();
                UUID conversacion = conversacion(persona, usuario());
                for (int i = 0; i < 5; i++) {
                    subidas.add(hilos.submit(() -> {
                        largada.await();
                        var foto = new ArchivoSubido(10 * MB, () -> foto(10 * MB));
                        return chat.subir(conversacion, foto, null, como(persona))
                                .bytes();
                    }));
                }
            }
            largada.countDown();
            for (var s : subidas) {
                assertThat(s.get()).isEqualTo(10L * MB);
            }
        }
    }

    /** Un JPEG bien armado de ese peso exacto: medidas, un barrido largo y fin. */
    private static byte[] foto(int bytes) {
        byte[] f = new byte[bytes];
        byte[] cabeza = {
            (byte) 0xFF,
            (byte) 0xD8,
            (byte) 0xFF,
            (byte) 0xC0,
            0,
            11,
            8,
            0,
            1,
            0,
            1,
            1,
            1,
            0x11,
            0,
            (byte) 0xFF,
            (byte) 0xDA,
            0,
            8,
            1,
            1,
            0,
            0,
            63,
            0
        };
        System.arraycopy(cabeza, 0, f, 0, cabeza.length);
        f[bytes - 2] = (byte) 0xFF;
        f[bytes - 1] = (byte) 0xD9;
        return f;
    }
}
