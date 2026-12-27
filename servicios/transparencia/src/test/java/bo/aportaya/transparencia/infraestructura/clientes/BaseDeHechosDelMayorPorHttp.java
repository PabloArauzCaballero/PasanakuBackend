package bo.aportaya.transparencia.infraestructura.clientes;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.web.clientes.ConfiguracionDeCircuito;
import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/** Dos duenos HTTP de verdad que responden los ejemplos de los pactos, para {@link HechosDelMayorPorHttp}. */
abstract class BaseDeHechosDelMayorPorHttp {

    protected static final ObjectMapper JSON = new ObjectMapper();
    protected static final CredencialDeServicio SERVICIO = CredencialDeServicio.fija("token-de-servicio-transparencia");
    protected static final OffsetDateTime DESDE = OffsetDateTime.parse("2026-12-01T00:00:00Z");
    protected static final OffsetDateTime HASTA = OffsetDateTime.parse("2026-12-31T00:00:00Z");
    protected static final UUID CON_ASIENTOS = UUID.fromString("f7200000-0000-4000-8000-000000000001");
    protected static final UUID SIN_ASIENTOS = UUID.fromString("f7200000-0000-4000-8000-000000000002");

    /** Un dueno doblado: lo que responde, cuanto tarda y lo que vio llegar. */
    static final class Duenio {
        HttpServer servidor;
        volatile int estado = 200;
        volatile String cuerpo = "{}";
        volatile long demoraMs = 0;
        final AtomicReference<String> autorizacion = new AtomicReference<>();
        final AtomicReference<String> consulta = new AtomicReference<>();
        final AtomicInteger peticiones = new AtomicInteger();

        void arrancar() throws IOException {
            servidor = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
            servidor.createContext("/", intercambio -> {
                peticiones.incrementAndGet();
                autorizacion.set(intercambio.getRequestHeaders().getFirst("Authorization"));
                consulta.set(intercambio.getRequestURI().getRawQuery());
                try {
                    Thread.sleep(demoraMs);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                byte[] bytes = cuerpo.getBytes(StandardCharsets.UTF_8);
                intercambio.getResponseHeaders().add("Content-Type", "application/json");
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

        void apagar() {
            if (servidor != null) {
                servidor.stop(0);
                servidor = null;
            }
        }
    }

    protected final Duenio mayor = new Duenio();
    protected final Duenio aportes = new Duenio();

    @AfterEach
    void apagar() {
        mayor.apagar();
        aportes.apagar();
    }

    protected static JsonNode pacto(String nombre) throws IOException {
        Path p = Path.of("").toAbsolutePath();
        String ruta = "contratos/pactos/" + nombre + ".json";
        while (p != null && !Files.isRegularFile(p.resolve(ruta))) {
            p = p.getParent();
        }
        assertThat(p).as("el pacto " + nombre + " existe").isNotNull();
        return JSON.readTree(Files.readString(p.resolve(ruta), StandardCharsets.UTF_8));
    }

    protected static String ejemplo(String pacto, String interaccion) throws IOException {
        for (JsonNode i : pacto(pacto).path("interacciones")) {
            if (interaccion.equals(i.path("id").asText())) {
                return i.at("/respuesta/ejemplo").toString();
            }
        }
        throw new IllegalStateException("el pacto " + pacto + " no tiene " + interaccion);
    }

    protected HechosDelMayorPorHttp adaptador(CredencialDeServicio credencial, ConfiguracionDeCircuito circuito)
            throws IOException {
        mayor.apagar();
        aportes.apagar();
        mayor.arrancar();
        aportes.arrancar();
        return construir(credencial, circuito);
    }

    protected HechosDelMayorPorHttp construir(CredencialDeServicio credencial, ConfiguracionDeCircuito circuito) {
        var fabrica = new SimpleClientHttpRequestFactory();
        fabrica.setConnectTimeout(500);
        fabrica.setReadTimeout(400);
        return new HechosDelMayorPorHttp(
                RestClient.builder().requestFactory(fabrica), mayor.url(), aportes.url(), circuito, credencial);
    }

    protected static final String NOMBRE_HECHOS = "transparencia-nucleo-financiero-hechos-del-grupo";
    protected static final String NOMBRE_EXCEPCIONES = "transparencia-aportes-excepciones-del-grupo";
}
