package bo.aportaya.nucleofinanciero.infraestructura;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.nucleofinanciero.infraestructura.clientes.HechosPorHttp;
import bo.aportaya.plataforma.dominio.Moneda;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.client.RestClient;

/**
 * Con un {@code aportes} anterior a la 4.7.0, que contesta 404 a la pregunta unica (condicion 228), el estado de pagos de cada grupo
 * se pregunta de a varios y con el token de la persona. {@code grupos} y {@code aportes} son dobles HTTP locales (regla 65); no cubre los procesos reales.
 */
class HechosEnParaleloTest {

    private static final int GRUPOS = 4;

    private final UUID usuario = UUID.randomUUID();
    private final List<String> credenciales = new CopyOnWriteArrayList<>();
    /** Ninguna consulta de estado contesta hasta que las cuatro esten en vuelo: en fila, la barrera vence y responde 500. */
    private final CyclicBarrier todasEnVuelo = new CyclicBarrier(GRUPOS);

    private final ExecutorService hilosDelDoble = Executors.newFixedThreadPool(GRUPOS + 1);
    private HttpServer doble;
    private HechosPorHttp hechos;

    @BeforeEach
    void levantar() throws IOException {
        doble = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        doble.setExecutor(hilosDelDoble);
        doble.createContext("/", x -> {
            credenciales.add(String.valueOf(x.getRequestHeaders().getFirst("Authorization")));
            int estado = 200;
            String cuerpo;
            if (x.getRequestURI().getPath().equals("/grupos/participaciones")) {
                cuerpo = "[" + "{\"participanteId\":\"%s\"},".repeat(GRUPOS - 1) + "{\"participanteId\":\"%s\"}]";
                cuerpo = cuerpo.formatted(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());
            } else if (x.getRequestURI().getPath().equals("/aportes/mis-compromisos")) {
                cuerpo = "{}";
                estado = 404;
            } else {
                cuerpo =
                        "{\"deudaVigente\":\"0.00\",\"porAportar\":\"25.00\",\"obligacionesAbiertas\":1,\"moneda\":\"BOB\"}";
                try {
                    todasEnVuelo.await(2, TimeUnit.SECONDS);
                } catch (Exception enFila) {
                    estado = 500;
                }
            }
            byte[] bytes = cuerpo.getBytes(StandardCharsets.UTF_8);
            x.getResponseHeaders().add("Content-Type", "application/json");
            x.sendResponseHeaders(estado, bytes.length);
            x.getResponseBody().write(bytes);
            x.close();
        });
        doble.start();
        String url = "http://127.0.0.1:" + doble.getAddress().getPort();
        hechos = new HechosPorHttp(RestClient.builder(), url, url);
        SecurityContextHolder.getContext()
                .setAuthentication(new JwtAuthenticationToken(Jwt.withTokenValue("token-de-la-persona")
                        .header("alg", "none")
                        .subject(usuario.toString())
                        .build()));
    }

    @AfterEach
    void bajar() {
        SecurityContextHolder.clearContext();
        doble.stop(0);
        hilosDelDoble.shutdownNow();
    }

    @Test
    @DisplayName("cuatro grupos se preguntan a la vez, todos con el token de la persona, y la suma es la misma")
    void aLaVezYConElToken() {
        assertThat(hechos.comprometidoEnPozos(usuario, Moneda.BOB).orElseThrow().toString())
                .isEqualTo("100.00");
        // Seis y no cinco: antes se intenta la pregunta unica, que un aportes anterior contesta con 404.
        assertThat(credenciales)
                .as("la unica, los grupos y uno por grupo")
                .hasSize(GRUPOS + 2)
                .containsOnly("Bearer token-de-la-persona");
        assertThat(SecurityContextHolder.getContext().getAuthentication())
                .as("la sesion de quien pregunto sigue en su hilo")
                .isNotNull();
    }
}
