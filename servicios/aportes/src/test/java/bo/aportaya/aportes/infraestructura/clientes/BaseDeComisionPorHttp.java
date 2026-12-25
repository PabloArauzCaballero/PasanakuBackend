package bo.aportaya.aportes.infraestructura.clientes;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.aportes.aplicacion.ComisionDePasanaku.Pedido;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/** H3.S8.M3 · armado compartido de las pruebas del adaptador hacia tarifas (doble HTTP del JDK y pacto). */
abstract class BaseDeComisionPorHttp {

    static final ObjectMapper JSON = new ObjectMapper();
    static final UUID PERIODO = UUID.fromString("c8300000-0000-4000-8000-0000000000a1");
    static final UUID GRUPO = UUID.fromString("c8300000-0000-4000-8000-0000000000a2");

    /**
     * Un `tarifas` de ensayo: guarda lo que recibe y responde lo que se le diga, a veces tarde. Como la real, contesta 400
     * a una clave que no es UUID: un doble que la aceptaba tapo que no se podia emitir ninguna orden (2026-12-25).
     */
    static final class TarifasDeEnsayo implements AutoCloseable {
        private final HttpServer servidor;
        final List<String> cuerpos = new CopyOnWriteArrayList<>();
        final List<String> claves = new CopyOnWriteArrayList<>();
        final List<String> rutas = new CopyOnWriteArrayList<>();
        final AtomicInteger peticiones = new AtomicInteger();
        volatile int estado = 201;
        volatile String respuesta = "{}";
        volatile long demoraMs = 0;

        TarifasDeEnsayo() {
            try {
                servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            } catch (IOException e) {
                throw new IllegalStateException(e);
            }
            servidor.createContext("/", intercambio -> {
                peticiones.incrementAndGet();
                rutas.add(intercambio.getRequestMethod() + " "
                        + intercambio.getRequestURI().getPath());
                claves.add(String.valueOf(intercambio.getRequestHeaders().getFirst("Idempotency-Key")));
                cuerpos.add(new String(intercambio.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                if (demoraMs > 0) {
                    try {
                        Thread.sleep(demoraMs);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                }
                boolean claveValida =
                        claves.get(claves.size() - 1).matches("[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}");
                byte[] cuerpo =
                        (claveValida ? respuesta : "{\"codigo\":\"AP-VAL-02\"}").getBytes(StandardCharsets.UTF_8);
                intercambio.getResponseHeaders().add("Content-Type", "application/json");
                intercambio.sendResponseHeaders(claveValida ? estado : 400, cuerpo.length);
                try (var salida = intercambio.getResponseBody()) {
                    salida.write(cuerpo);
                }
            });
            servidor.start();
        }

        String url() {
            return "http://127.0.0.1:" + servidor.getAddress().getPort();
        }

        TarifasDeEnsayo responde(int estado, String cuerpo) {
            this.estado = estado;
            this.respuesta = cuerpo;
            return this;
        }

        void caer() {
            servidor.stop(0);
        }

        @Override
        public void close() {
            servidor.stop(0);
        }
    }

    static ComisionDePasanakuPorHttp contra(TarifasDeEnsayo tarifas) {
        var fabrica = new SimpleClientHttpRequestFactory();
        fabrica.setConnectTimeout(300);
        fabrica.setReadTimeout(300);
        return new ComisionDePasanakuPorHttp(RestClient.builder().requestFactory(fabrica), tarifas.url(), "GENERAL");
    }

    static Pedido pedido(String cuota, Moneda moneda) {
        return new Pedido(PERIODO, GRUPO, Dinero.de(cuota, moneda), "orden-comision:k-1");
    }

    static JsonNode pacto() throws IOException {
        Path p = Path.of("").toAbsolutePath();
        while (p != null && !Files.isRegularFile(p.resolve("contratos/pactos/aportes-tarifas-cotizar-comision.json"))) {
            p = p.getParent();
        }
        assertThat(p).as("el pacto existe").isNotNull();
        return JSON.readTree(Files.readString(
                p.resolve("contratos/pactos/aportes-tarifas-cotizar-comision.json"), StandardCharsets.UTF_8));
    }

    static JsonNode interaccion(JsonNode pacto, String id) {
        for (JsonNode i : pacto.path("interacciones")) {
            if (id.equals(i.path("id").asText())) {
                return i;
            }
        }
        throw new IllegalStateException("el pacto no tiene la interaccion " + id);
    }

    // ---------------------------------------------------------------- correcto

}
