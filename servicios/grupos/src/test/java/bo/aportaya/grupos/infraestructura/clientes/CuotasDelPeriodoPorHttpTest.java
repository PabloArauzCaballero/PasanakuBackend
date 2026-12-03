package bo.aportaya.grupos.infraestructura.clientes;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.grupos.dominio.puertos.CuotasDelPeriodo.Estado;
import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * R8-18 · si un periodo tiene cuotas, preguntado por el contrato de `aportes` ({@code GET /aportes/periodos/{id}/cuotas})
 * contra un servidor HTTP real del JDK que hace de «aportes» (DOBLE declarado; el `aportes` real se ejercita en el stack).
 * Correcto: 200 con conteo positivo → con cuotas; 200 con cero → sin cuotas. Limite: demora mayor al tiempo maximo, sin
 * credencial. Invalido: 403, 500, cuerpo de otro periodo o sin conteo. Ante la duda, vacio: la reconciliacion lo cuenta como «sin respuesta».
 */
class CuotasDelPeriodoPorHttpTest {

    private static final UUID PERIODO = UUID.randomUUID();
    private static final String TOKEN_DE_SERVICIO = "token-de-servicio-grupos";

    private HttpServer servidor;
    private volatile int estado = 200;
    private volatile String cuerpo = "{}";
    private volatile long demoraMs;
    private final List<String> pedidos = new CopyOnWriteArrayList<>();
    private RestClient.Builder constructor;
    private String url;

    @BeforeEach
    void levantar() throws IOException {
        servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        servidor.createContext("/", intercambio -> {
            pedidos.add(intercambio.getRequestURI().getPath() + " "
                    + intercambio.getRequestHeaders().getFirst("Authorization"));
            try {
                if (demoraMs > 0) Thread.sleep(demoraMs);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            byte[] b = cuerpo.getBytes(StandardCharsets.UTF_8);
            intercambio.getResponseHeaders().add("Content-Type", "application/json");
            intercambio.sendResponseHeaders(estado, b.length);
            try (var salida = intercambio.getResponseBody()) {
                salida.write(b);
            }
        });
        servidor.start();
        var fabrica = new SimpleClientHttpRequestFactory();
        fabrica.setConnectTimeout(Duration.ofMillis(400));
        fabrica.setReadTimeout(Duration.ofMillis(400));
        constructor = RestClient.builder().requestFactory(fabrica);
        url = "http://127.0.0.1:" + servidor.getAddress().getPort();
    }

    @AfterEach
    void bajar() {
        servidor.stop(0);
    }

    private CuotasDelPeriodoPorHttp cliente() {
        return new CuotasDelPeriodoPorHttp(constructor, url, CredencialDeServicio.fija(TOKEN_DE_SERVICIO));
    }

    @Test
    @DisplayName("Correcto: 200 con conteo positivo es «con cuotas», y se pregunta con el token de servicio de grupos")
    void conCuotas() {
        estado = 200;
        cuerpo = "{\"periodoId\":\"" + PERIODO + "\",\"generadas\":3}";

        assertThat(cliente().delPeriodo(PERIODO)).contains(Estado.CON_CUOTAS);
        assertThat(pedidos).containsExactly("/aportes/periodos/" + PERIODO + "/cuotas Bearer " + TOKEN_DE_SERVICIO);
    }

    @Test
    @DisplayName("Correcto: 200 con cero es «sin cuotas»")
    void sinCuotas() {
        estado = 200;
        cuerpo = "{\"periodoId\":\"" + PERIODO + "\",\"generadas\":0}";

        assertThat(cliente().delPeriodo(PERIODO)).contains(Estado.SIN_CUOTAS);
    }

    @Test
    @DisplayName("Invalido: un 403, un 500, el conteo de otro periodo o un cuerpo sin conteo no dicen nada: vacio")
    void respuestasQueNoDicenNada() {
        estado = 200;
        cuerpo = "{\"periodoId\":\"" + UUID.randomUUID() + "\",\"generadas\":0}";
        assertThat(cliente().delPeriodo(PERIODO)).isEmpty();
        cuerpo = "{\"periodoId\":\"" + PERIODO + "\"}";
        assertThat(cliente().delPeriodo(PERIODO)).isEmpty();
        estado = 403;
        cuerpo = "{\"codigo\":\"AP-SEG-01\"}";
        assertThat(cliente().delPeriodo(PERIODO)).isEmpty();
        estado = 500;
        cuerpo = "{}";
        assertThat(cliente().delPeriodo(PERIODO)).isEmpty();
    }

    @Test
    @DisplayName("Limite: aportes tarda mas que el tiempo maximo, o grupos no tiene credencial de servicio: vacio")
    void limites() {
        demoraMs = 900;
        assertThat(cliente().delPeriodo(PERIODO)).isEmpty();
        demoraMs = 0;
        pedidos.clear();
        assertThat(new CuotasDelPeriodoPorHttp(constructor, url, CredencialDeServicio.ninguna()).delPeriodo(PERIODO))
                .isEmpty();
        assertThat(pedidos).isEmpty();
    }
}
