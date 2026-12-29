package bo.aportaya.publicidad.socios;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * DOBLE DECLARADO de otro servicio (regla 65) como servidor HTTP DE VERDAD en el loopback: responde un estado y un
 * cuerpo fijos, con demora opcional para ejercitar el timeout (98.8.4: el dependido que no responde a tiempo). Guarda
 * la ultima cabecera Authorization, la Idempotency-Key y el cuerpo recibido. Mismo patron que BilleteraPorHttpTest.
 */
final class ServidorHttpDePrueba implements AutoCloseable {

    final AtomicReference<String> autorizacion = new AtomicReference<>();
    final AtomicReference<String> clave = new AtomicReference<>();
    final AtomicReference<String> cuerpoRecibido = new AtomicReference<>();
    final AtomicReference<String> ruta = new AtomicReference<>();
    final AtomicInteger pedidos = new AtomicInteger();
    /** Al cerrar suelta la demora: {@code stop} espera al que atiende, y esa espera no es de la prueba. */
    private final CountDownLatch cerrado = new CountDownLatch(1);

    private final HttpServer servidor;

    ServidorHttpDePrueba(int estado, String cuerpo, long demoraMs) throws IOException {
        this(estado, cuerpo, demoraMs, "application/json");
    }

    ServidorHttpDePrueba(int estado, String cuerpo, long demoraMs, String tipo) throws IOException {
        servidor = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        servidor.createContext("/", intercambio -> {
            pedidos.incrementAndGet();
            autorizacion.set(intercambio.getRequestHeaders().getFirst("Authorization"));
            clave.set(intercambio.getRequestHeaders().getFirst("Idempotency-Key"));
            ruta.set(intercambio.getRequestURI().toString());
            cuerpoRecibido.set(new String(intercambio.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            try {
                cerrado.await(demoraMs, TimeUnit.MILLISECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            byte[] bytes = cuerpo.getBytes(StandardCharsets.UTF_8);
            intercambio.getResponseHeaders().add("Content-Type", tipo);
            intercambio.sendResponseHeaders(estado, bytes.length == 0 ? -1 : bytes.length);
            if (bytes.length > 0) {
                intercambio.getResponseBody().write(bytes);
            }
            intercambio.close();
        });
        servidor.start();
    }

    String url() {
        return "http://127.0.0.1:" + servidor.getAddress().getPort();
    }

    /** Un cliente con timeouts cortos: 500 ms de conexion, 400 ms de lectura. */
    static RestClient.Builder cliente() {
        var fabrica = new SimpleClientHttpRequestFactory();
        fabrica.setConnectTimeout(500);
        fabrica.setReadTimeout(400);
        return RestClient.builder().requestFactory(fabrica);
    }

    @Override
    public void close() {
        cerrado.countDown();
        servidor.stop(0);
    }
}
