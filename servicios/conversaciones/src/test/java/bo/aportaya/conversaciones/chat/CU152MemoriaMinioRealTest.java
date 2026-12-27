package bo.aportaya.conversaciones.chat;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.conversaciones.aplicacion.chat.CU152Adjuntos;
import bo.aportaya.conversaciones.aplicacion.chat.CU152Adjuntos.ArchivoSubido;
import bo.aportaya.conversaciones.infraestructura.chat.RastroDeLecturas;
import bo.aportaya.plataforma.dominio.ServicioNoDisponible;
import com.sun.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryType;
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
 * que quedo en uso al terminar cada recoleccion entera, y al final que no haya quedado nada de las fotos.
 */
class CU152MemoriaMinioRealTest extends BaseDelChat {

    private static final int MB = 1024 * 1024;
    private static final int FOTOS = 40;

    @Test
    @DisplayName(
            "concurrencia: 40 fotos de 10 MB a la vez se guardan todas, reintentando la que no entra, y lo ocupado no pasa del cupo del proceso")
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
        long alFinal = vivo();
        long total = Runtime.getRuntime().maxMemory();
        System.out.printf(
                "MEMORIA fotos=%d de 10 MB (%d MB en total) heap=%d MB cupo=%d MB base=%d MB maximo_ocupado=%d MB al_final=%d MB en %d ms%n",
                FOTOS,
                FOTOS * 10,
                total / MB,
                total / 3 / MB,
                base / MB,
                ocupado.get() / MB,
                alFinal / MB,
                (System.nanoTime() - inicio) / 1_000_000);
        // Tolerancia de UNA foto: el cupo cuenta lo que se reservo, y la que termina sigue en uso un instante hasta que
        // se
        // suelta, cuando otra ya entro. Con menos que eso la prueba daba rojo por cuando cayo la lectura, no por el
        // cupo.
        assertThat(ocupado.get() - base).isPositive().isLessThanOrEqualTo(total / 3 + 10L * MB);
        // Un cuarto de MB por foto: lo que quede de cada una se junta, y aca ya no hay ninguna en curso.
        assertThat(alFinal - base).isLessThanOrEqualTo(FOTOS * MB / 4L);
    }

    /**
     * Lo que sigue en uso, segun la propia recoleccion entera. No se lee despues: entre la recoleccion y la lectura las
     * subidas siguen, y con la maquina cargada se contaban ahi 20 MB que ya nadie usaba.
     */
    private static long vivo() {
        System.gc();
        var entera = ManagementFactory.getPlatformMXBeans(GarbageCollectorMXBean.class).stream()
                .filter(g -> g.getName().contains("Old") || g.getName().contains("MarkSweep"))
                .findFirst()
                .orElseThrow();
        var despues = entera.getLastGcInfo().getMemoryUsageAfterGc();
        return ManagementFactory.getMemoryPoolMXBeans().stream()
                .filter(p -> p.getType() == MemoryType.HEAP)
                .mapToLong(p -> despues.get(p.getName()).getUsed())
                .sum();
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
                        var foto = new ArchivoSubido(10 * MB, () -> FotoDeEnsayo.jpegDe(10 * MB));
                        while (true) { // como la app: quien recibe el 503 vuelve a mandar
                            try {
                                return chat.subir(conversacion, foto, null, como(persona))
                                        .bytes();
                            } catch (ServicioNoDisponible lleno) {
                                LockSupport.parkNanos(Duration.ofMillis(200).toNanos());
                            }
                        }
                    }));
                }
            }
            largada.countDown();
            for (var s : subidas) {
                assertThat(s.get()).isEqualTo(10L * MB);
            }
        }
    }
}
