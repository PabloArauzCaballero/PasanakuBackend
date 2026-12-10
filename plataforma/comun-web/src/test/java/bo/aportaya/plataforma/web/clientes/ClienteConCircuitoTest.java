package bo.aportaya.plataforma.web.clientes;

import static io.github.resilience4j.circuitbreaker.CircuitBreaker.State.CLOSED;
import static io.github.resilience4j.circuitbreaker.CircuitBreaker.State.OPEN;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * F1.L2.M13/M14 · el cliente unico de la plataforma (timeout, circuit breaker, credencial de SERVICIO, clave de
 * idempotencia) ejercitado de verdad contra un servidor HTTP real en tres niveles: correcto, limite e invalido.
 */
class ClienteConCircuitoTest {

    private static final int VENTANA = 4;

    private HttpServer servidor;
    private final AtomicInteger estado = new AtomicInteger(200);
    private final AtomicInteger peticiones = new AtomicInteger();
    private final List<String> autorizaciones = new CopyOnWriteArrayList<>();
    private final List<String> claves = new CopyOnWriteArrayList<>();
    private final List<String> trazas = new CopyOnWriteArrayList<>();
    private volatile long demoraMs = 0;
    private volatile long demoraDelCuerpoMs = 0;

    private String levantar() throws IOException {
        servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        servidor.createContext("/", intercambio -> {
            peticiones.incrementAndGet();
            autorizaciones.add(String.valueOf(intercambio.getRequestHeaders().getFirst("Authorization")));
            claves.add(String.valueOf(intercambio.getRequestHeaders().getFirst("Idempotency-Key")));
            trazas.add(String.valueOf(
                    intercambio.getRequestHeaders().getFirst(bo.aportaya.plataforma.web.traza.Traza.CABECERA)));
            dormir(demoraMs);
            byte[] cuerpo = "{\"ok\":true}".getBytes(StandardCharsets.UTF_8);
            intercambio.getResponseHeaders().add("Content-Type", "application/json");
            intercambio.sendResponseHeaders(estado.get(), cuerpo.length);
            intercambio.getResponseBody().flush();
            dormir(demoraDelCuerpoMs);
            intercambio.getResponseBody().write(cuerpo);
            intercambio.close();
        });
        servidor.start();
        return "http://127.0.0.1:" + servidor.getAddress().getPort();
    }

    private static void dormir(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    @AfterEach
    void cerrar() {
        if (servidor != null) {
            servidor.stop(0);
        }
    }

    private ClienteConCircuito cliente(String url, int lecturaMs) {
        var fabrica = new SimpleClientHttpRequestFactory();
        fabrica.setConnectTimeout(300);
        fabrica.setReadTimeout(lecturaMs);
        return new ClienteConCircuito(
                RestClient.builder().requestFactory(fabrica),
                url,
                "dependido",
                new ConfiguracionDeCircuito(VENTANA, 50, Duration.ofSeconds(30), 2));
    }

    record Ok(boolean ok) {}

    @Test
    @DisplayName("CORRECTO · la credencial de servicio y la clave de idempotencia viajan; el circuito sigue cerrado")
    void correcto() throws IOException {
        var cliente = cliente(levantar(), 1000);
        var credencial = CredencialDeServicio.fija("token-de-servicio");

        assertThat(cliente.consultarComoServicio("/x", Ok.class, credencial)).contains(new Ok(true));
        assertThat(cliente.pedirComoServicio("/y", java.util.Map.of("a", 1), "clave-1", Ok.class, credencial))
                .contains(new Ok(true));

        assertThat(autorizaciones).containsExactly("Bearer token-de-servicio", "Bearer token-de-servicio");
        assertThat(claves).containsExactly("null", "clave-1");
        assertThat(trazas).as("la traza se propaga siempre").doesNotContain("null");
        assertThat(cliente.estado()).isEqualTo(CLOSED);
    }

    @Test
    @DisplayName("LIMITE · sin credencial de servicio NO sale la peticion; un 4xx es respuesta y no abre el circuito")
    void limite() throws IOException {
        var cliente = cliente(levantar(), 1000);

        assertThat(cliente.consultarComoServicio("/x", Ok.class, CredencialDeServicio.ninguna()))
                .isEmpty();
        assertThat(cliente.pedirComoServicio("/y", "{}", "k", Ok.class, CredencialDeServicio.fija("  ")))
                .isEmpty();
        assertThat(peticiones.get())
                .as("sin credencial no llega nada al dependido")
                .isZero();

        estado.set(403);
        for (int i = 0; i < VENTANA * 2; i++) {
            assertThat(cliente.consultarComoServicio("/x", Ok.class, CredencialDeServicio.fija("t")))
                    .isEmpty();
        }
        assertThat(cliente.estado()).as("un 403 no es caida del dependido").isEqualTo(CLOSED);
    }

    @Test
    @DisplayName(
            "INVALIDO · 5xx abre el circuito y abierto no llama; timeout cuenta como fallo; sin clave no hay pedido")
    void invalido() throws IOException {
        var cliente = cliente(levantar(), 200);
        var credencial = CredencialDeServicio.fija("t");

        estado.set(503);
        for (int i = 0; i < VENTANA; i++) {
            assertThatThrownBy(() -> cliente.consultarComoServicio("/x", Ok.class, credencial))
                    .isInstanceOf(bo.aportaya.plataforma.dominio.ErrorDeDominio.class);
        }
        assertThat(cliente.estado()).isEqualTo(OPEN);
        int antes = peticiones.get();
        estado.set(200);
        Optional<Ok> abierto = cliente.consultarComoServicio("/x", Ok.class, credencial);
        assertThat(abierto).as("circuito abierto: vacio, falla cerrado").isEmpty();
        assertThat(peticiones.get()).isEqualTo(antes);

        // El timeout: un dependido lento es una caida.
        var lento = cliente(servidorNuevoLento(), 150);
        for (int i = 0; i < VENTANA; i++) {
            assertThat(lento.consultarComoServicio("/x", Ok.class, credencial)).isEmpty();
        }
        assertThat(lento.estado()).isEqualTo(OPEN);

        assertThatThrownBy(() -> cliente.pedirComoServicio("/y", "{}", " ", Ok.class, credencial))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private String servidorNuevoLento() throws IOException {
        servidor.stop(0);
        demoraMs = 600;
        return levantar();
    }

    @Test
    @DisplayName(
            "INVALIDO · las cabeceras llegan y el cuerpo no: es un timeout, sale vacio (no un 500) y cuenta como fallo")
    void elCuerpoQueNoLlegaEsUnTimeout() throws IOException {
        var cliente = cliente(levantar(), 150);
        demoraDelCuerpoMs = 600;

        // TEST, 2026-12-10: el dependido contesto las cabeceras y tardo en el cuerpo; grupos respondio 500 al invitar.
        assertThat(cliente.consultar("/x", Ok.class)).isEmpty();
        assertThat(cliente.consultarPorCuerpo("/x", java.util.Map.of("a", 1), Ok.class))
                .isEmpty();
        assertThat(cliente.pedir("/x", java.util.Map.of("a", 1), "clave", Ok.class))
                .isEmpty();
        assertThatThrownBy(() ->
                        cliente.ejecutar(rest -> rest.get().uri("/x").retrieve().body(Ok.class)))
                .as("ejecutar propaga la caida con su tipo, para quien la trata como red caida")
                .isInstanceOf(org.springframework.web.client.ResourceAccessException.class);

        assertThat(cliente.estado()).as("cuatro de cuatro fallaron").isEqualTo(OPEN);
    }
}
