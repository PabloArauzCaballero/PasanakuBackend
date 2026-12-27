package bo.aportaya.conversaciones.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.conversaciones.aplicacion.chat.CU152Adjuntos;
import bo.aportaya.conversaciones.aplicacion.chat.CU152Adjuntos.ArchivoSubido;
import bo.aportaya.conversaciones.aplicacion.soporte.CU160Conversar.Lado;
import bo.aportaya.conversaciones.dominio.chat.ErroresDelChat.NoEncontrado;
import bo.aportaya.conversaciones.infraestructura.chat.RastroDeLecturas;
import bo.aportaya.plataforma.archivos.AlmacenDeArchivos;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.time.Duration;
import java.util.ArrayList;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Condicion 127 · chat y soporte: primero el permiso y el peso, despues el archivo; y muchos a la vez no se acumulan. */
class CU152PermisoAntesDeLeerTest extends BaseDeSoporte {

    private static final int MB = 1024 * 1024;

    private final AtomicInteger lecturas = new AtomicInteger();

    private ArchivoSubido contado(int bytes) {
        return new ArchivoSubido(bytes, () -> {
            lecturas.incrementAndGet();
            return CU152AdjuntosTest.jpeg(bytes);
        });
    }

    @Test
    @DisplayName("rechaza la conversacion y el ticket de otra persona sin leer el archivo")
    void sinPermiso() {
        UUID duena = usuario();
        UUID ajena = usuario();
        UUID conversacion = conversacion(duena, usuario());
        UUID ticket = ticketDe(duena);

        assertThatThrownBy(() -> cuAdjuntos.subir(conversacion, contado(1000), null, como(ajena)))
                .isInstanceOf(NoEncontrado.class);
        assertThatThrownBy(() -> fotos.subir(ticket, Lado.PERSONA, contado(1000), como(ajena)))
                .isInstanceOf(NoEncontrado.class);
        assertThat(lecturas).hasValue(0);
        assertThat(almacen.objetos).isEmpty();
    }

    @Test
    @DisplayName("rechaza un byte pasado de 10 MB, y el vacio, sin leerlo; justo 10 MB si se lee y entra")
    void peso() {
        UUID persona = usuario();
        UUID conversacion = conversacion(persona, usuario());
        UUID ticket = ticketDe(persona);
        for (int bytes : new int[] {10 * MB + 1, 0}) {
            assertThatThrownBy(() -> cuAdjuntos.subir(conversacion, contado(bytes), null, como(persona)))
                    .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU152-03"));
            assertThatThrownBy(() -> fotos.subir(ticket, Lado.PERSONA, contado(bytes), como(persona)))
                    .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU160-05"));
        }
        assertThat(lecturas).hasValue(0);

        assertThat(cuAdjuntos
                        .subir(conversacion, contado(10 * MB), null, como(persona))
                        .bytes())
                .isEqualTo(10 * MB);
        assertThat(fotos.subir(ticket, Lado.PERSONA, contado(10 * MB), como(persona))
                        .bytes())
                .isEqualTo(10 * MB);
        assertThat(lecturas).hasValue(2);
    }

    @Test
    @DisplayName("concurrencia: 40 fotos de 10 MB a la vez entran todas, sin mas en memoria que el cupo del proceso")
    void muchasALaVez() throws Exception {
        var enMemoria = new AtomicLong();
        var maximo = new AtomicLong();
        var chat = chatQueAvisaAlGuardar(() -> enMemoria.addAndGet(-10L * MB));
        var largada = new CountDownLatch(1);
        var subidas = new ArrayList<Future<Long>>();
        try (var hilos = Executors.newFixedThreadPool(40)) {
            for (int p = 0; p < 8; p++) {
                UUID persona = usuario();
                UUID conversacion = conversacion(persona, usuario());
                for (int i = 0; i < 5; i++) {
                    subidas.add(hilos.submit(() -> {
                        largada.await();
                        var foto = new ArchivoSubido(10 * MB, () -> {
                            maximo.accumulateAndGet(enMemoria.addAndGet(10L * MB), Math::max);
                            return CU152AdjuntosTest.jpeg(10 * MB);
                        });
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
        assertThat(maximo.get())
                .isPositive()
                .isLessThanOrEqualTo(Math.max(10L * MB, Runtime.getRuntime().maxMemory() / 3 / 4));
    }

    /** El almacen de ensayo sin quedarse con los bytes: lo que se mide es la subida, no el doble. */
    private CU152Adjuntos chatQueAvisaAlGuardar(Runnable guardado) {
        var doble = (AlmacenDeArchivos) Proxy.newProxyInstance(
                getClass().getClassLoader(), new Class<?>[] {AlmacenDeArchivos.class}, (yo, metodo, args) -> {
                    try {
                        return metodo.invoke(almacen, args);
                    } catch (InvocationTargetException e) {
                        throw e.getCause();
                    } finally {
                        if ("guardar".equals(metodo.getName())) {
                            almacen.objetos.clear();
                            guardado.run();
                        }
                    }
                });
        return new CU152Adjuntos(
                tx,
                acceso,
                adjuntos,
                mensajes,
                new RastroDeLecturas(),
                limite,
                AlmacenDeEnsayo.proveedor(doble),
                10L * MB,
                5L * MB,
                Duration.ofMinutes(5),
                Duration.ofMinutes(5));
    }
}
