package bo.aportaya.nucleofinanciero.infraestructura;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.nucleofinanciero.infraestructura.clientes.HechosPorHttp;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.client.RestClient;

/**
 * El respaldo ante un {@code aportes} anterior (404 a la pregunta unica), cuando algo va mal: no saber es vacio, en pocos segundos, y
 * lo de quien ya fallo no queda en la fila de los demas. {@code grupos} y {@code aportes} son dobles HTTP locales (regla 65), con los
 * tiempos maximos de verdad.
 */
class EstadoGrupoPorGrupoTest {

    private static final String UNICA = "/aportes/mis-compromisos";
    private static final String BIEN =
            "{\"deudaVigente\":\"0.00\",\"porAportar\":\"25.00\",\"obligacionesAbiertas\":1,\"moneda\":\"BOB\"}";

    private final AtomicInteger consultasDeEstado = new AtomicInteger();
    private final CountDownLatch soltar = new CountDownLatch(1);
    private final ExecutorService hilosDelDoble = Executors.newCachedThreadPool();
    private volatile int laUnica = 404;
    private volatile int cuantosGrupos = 3;
    private volatile int losEstados = 200;
    private volatile boolean colgado;
    private volatile boolean gruposColgado;
    private HttpServer doble;
    private HechosPorHttp hechos;

    @BeforeEach
    void levantar() throws IOException {
        doble = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        doble.setExecutor(hilosDelDoble);
        doble.createContext("/", x -> {
            String ruta = x.getRequestURI().getPath();
            int estado = 200;
            String cuerpo = BIEN;
            if (ruta.equals("/grupos/participaciones")) {
                esperar(gruposColgado);
                List<String> lista = new ArrayList<>();
                for (int i = 0; i < cuantosGrupos; i++) {
                    lista.add("{\"participanteId\":\"" + UUID.randomUUID() + "\"}");
                }
                cuerpo = lista.toString();
            } else if (ruta.equals(UNICA)) {
                esperar(laUnica == 0);
                estado = laUnica;
            } else {
                consultasDeEstado.incrementAndGet();
                esperar(colgado);
                estado = losEstados;
            }
            byte[] bytes = cuerpo.getBytes(StandardCharsets.UTF_8);
            x.getResponseHeaders().add("Content-Type", "application/json");
            x.sendResponseHeaders(estado, bytes.length);
            x.getResponseBody().write(bytes);
            x.close();
        });
        doble.start();
        String url = "http://127.0.0.1:" + doble.getAddress().getPort();
        var tiempos = new SimpleClientHttpRequestFactory();
        tiempos.setConnectTimeout(Duration.ofSeconds(1));
        tiempos.setReadTimeout(Duration.ofSeconds(3));
        hechos = new HechosPorHttp(RestClient.builder().requestFactory(tiempos), url, url);
    }

    private void esperar(boolean si) {
        try {
            if (si) {
                soltar.await();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    @AfterEach
    void bajar() {
        soltar.countDown();
        SecurityContextHolder.clearContext();
        doble.stop(0);
        hilosDelDoble.shutdownNow();
    }

    private Optional<Dinero> comprometido() {
        UUID quien = UUID.randomUUID();
        SecurityContextHolder.getContext()
                .setAuthentication(new JwtAuthenticationToken(Jwt.withTokenValue("t")
                        .header("alg", "none")
                        .subject(quien.toString())
                        .build()));
        return hechos.comprometidoEnPozos(quien, Moneda.BOB);
    }

    @Test
    @DisplayName(
            "limite · 49 grupos se suman; con 50 justos la lista puede venir cortada: no se sabe, y ni se pregunta")
    void listaCortada() {
        cuantosGrupos = 49;
        assertThat(comprometido().orElseThrow().toString()).isEqualTo("1225.00");

        consultasDeEstado.set(0);
        cuantosGrupos = 50;
        assertThat(comprometido()).isEmpty();
        assertThat(consultasDeEstado).hasValue(0);
    }

    @Test
    @DisplayName("invalido · si la pregunta unica da 5xx no se pregunta grupo por grupo: no se sabe")
    void cincoXx() {
        for (int codigo : new int[] {500, 503}) {
            laUnica = codigo;
            assertThat(comprometido()).as("" + codigo).isEmpty();
        }
        assertThat(consultasDeEstado).hasValue(0);
    }

    @Test
    @DisplayName("invalido · al primer grupo que falla se dejan de pedir los que faltan")
    void primerFallo() {
        cuantosGrupos = 40;
        losEstados = 500;

        assertThat(comprometido()).isEmpty();
        // Como mucho las ocho que ya estaban en vuelo: detras de una que fallo no sale ninguna.
        assertThat(consultasDeEstado.get()).isLessThanOrEqualTo(8);
    }

    @Test
    @DisplayName(
            "invalido · aportes colgado y diez personas a la vez: ninguna espera mas que el plazo, y al volver no queda fila")
    void colgado() throws Exception {
        cuantosGrupos = 14;
        colgado = true;
        assertThat(laMasLenta(10)).isLessThan(Duration.ofMillis(4_500));

        colgado = false;
        soltar.countDown();
        assertThat(comprometido().orElseThrow().toString()).isEqualTo("350.00");
    }

    @ParameterizedTest(name = "se cuelga la pregunta unica: {0}; si no, la lista de grupos")
    @ValueSource(booleans = {true, false})
    @DisplayName("invalido · colgada la pregunta unica, o la lista de grupos: tambien corta en el plazo")
    void colgadaLaPrimera(boolean laUnicaSeCuelga) throws Exception {
        laUnica = laUnicaSeCuelga ? 0 : 404;
        gruposColgado = !laUnicaSeCuelga;

        assertThat(laMasLenta(3)).isLessThan(Duration.ofMillis(4_500));
        assertThat(consultasDeEstado).hasValue(0);
    }

    /** Todas a la vez, y todas tienen que terminar sin saber. */
    private Duration laMasLenta(int personas) throws Exception {
        List<Future<Duration>> todas = new ArrayList<>();
        try (var hilos = Executors.newFixedThreadPool(personas)) {
            for (int i = 0; i < personas; i++) {
                todas.add(hilos.submit(() -> {
                    long desde = System.nanoTime();
                    assertThat(comprometido()).isEmpty();
                    return Duration.ofNanos(System.nanoTime() - desde);
                }));
            }
        }
        Duration peor = Duration.ZERO;
        for (var una : todas) {
            peor = una.get().compareTo(peor) > 0 ? una.get() : peor;
        }
        return peor;
    }
}
