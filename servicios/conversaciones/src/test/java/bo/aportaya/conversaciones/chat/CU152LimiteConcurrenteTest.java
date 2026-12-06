package bo.aportaya.conversaciones.chat;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.conversaciones.aplicacion.chat.CU152Adjuntos.ArchivoSubido;
import bo.aportaya.conversaciones.dominio.chat.ErroresDelChat;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * R0 H-2 · el limite de envio por persona (C8) no se evade con pedidos CONCURRENTES: el conteo y la escritura van en la
 * misma transaccion, serializada por persona con un candado consultivo. Contra PostgreSQL real, con hilos que largan
 * juntos. Datos SINTETICOS.
 */
class CU152LimiteConcurrenteTest extends BaseDelChat {

    private static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0};

    @Test
    @DisplayName(
            "concurrencia: 25 subidas de la misma persona → exactamente 10 aceptadas y 15 con 429 AP-CU152-05 (R0 H-2)")
    void adjuntosConcurrentes() throws Exception {
        UUID cliente = usuario();
        UUID c = conversacion(cliente, usuario());

        var resultados =
                enParalelo(25, i -> () -> cuAdjuntos.subir(c, new ArchivoSubido(4, JPEG), null, como(cliente)));

        assertThat(aceptados(resultados)).isEqualTo(10);
        assertThat(rechazadosPorLimite(resultados)).isEqualTo(15);
        assertThat(contar("SELECT count(*) FROM conversaciones.adjunto_chat WHERE subido_por = ?", cliente))
                .isEqualTo(10);
        assertThat(almacen.objetos.size() - almacen.deBaja.size())
                .as("lo que se subio y quedo fuera del tope se da de baja en el almacen")
                .isEqualTo(10);
    }

    @Test
    @DisplayName(
            "concurrencia: 31 mensajes de la misma persona en 31 conversaciones → 30 guardados y 1 con 429 (R0 H-2)")
    void mensajesConcurrentesEntreConversaciones() throws Exception {
        UUID cliente = usuario();
        List<UUID> conversaciones = new ArrayList<>();
        for (int i = 0; i < 31; i++) {
            conversaciones.add(conversacion(cliente, usuario()));
        }

        var resultados = enParalelo(31, i -> () -> enviarTexto(conversaciones.get(i), cliente, "hola " + i));

        assertThat(aceptados(resultados)).isEqualTo(30);
        assertThat(rechazadosPorLimite(resultados)).isEqualTo(1);
        assertThat(contar(
                        "SELECT count(*) FROM conversaciones.mensaje_chat WHERE autor_id = ? AND tipo = 'TEXTO'",
                        cliente))
                .isEqualTo(30);
    }

    // ------------------------------------------------------------------ apoyo

    interface Tarea {
        Callable<Object> de(int indice);
    }

    /** Lanza {@code n} tareas que arrancan juntas; devuelve el valor o la excepcion de cada una. */
    static List<Object> enParalelo(int n, Tarea tarea) throws Exception {
        ExecutorService hilos = Executors.newFixedThreadPool(n);
        try {
            var largada = new CountDownLatch(1);
            List<Future<Object>> futuros = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                Callable<Object> c = tarea.de(i);
                futuros.add(hilos.submit(() -> {
                    largada.await();
                    try {
                        return c.call();
                    } catch (RuntimeException e) {
                        return e;
                    }
                }));
            }
            largada.countDown();
            List<Object> resultados = new ArrayList<>();
            for (var f : futuros) {
                resultados.add(f.get(60, TimeUnit.SECONDS));
            }
            return resultados;
        } finally {
            hilos.shutdownNow();
        }
    }

    static long aceptados(List<Object> resultados) {
        return resultados.stream().filter(r -> !(r instanceof Throwable)).count();
    }

    static long rechazadosPorLimite(List<Object> resultados) {
        return resultados.stream()
                .filter(r -> r instanceof ErroresDelChat.LimiteDeEnvio)
                .count();
    }
}
