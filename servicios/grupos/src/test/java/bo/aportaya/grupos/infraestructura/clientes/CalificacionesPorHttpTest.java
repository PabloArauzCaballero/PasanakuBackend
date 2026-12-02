package bo.aportaya.grupos.infraestructura.clientes;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * CU-137 · ADR-059 · La calificacion de cada ocupante, preguntada por el contrato de {@code transparencia}
 * ({@code GET /reputacion/calificaciones/de-personas}) contra un servidor HTTP real (el del JDK) que hace de
 * transparencia. DOBLE declarado en los tres niveles del contrato: correcto (con y sin historial, factores), limite
 * (repetidos, demora mayor que el tiempo maximo) e invalido (403, 5xx, cuerpo ilegible, alguien sin responder, alguien
 * que no se pidio, sin credencial). Ante la duda: vacio, y el inicio falla limpio. Datos sinteticos.
 */
class CalificacionesPorHttpTest {

    private static final String TOKEN_DE_SERVICIO = "token-de-servicio-grupos";
    private static final UUID ANA = UUID.fromString("00000000-0000-4000-8000-0000000000a1");
    private static final UUID BETO = UUID.fromString("00000000-0000-4000-8000-0000000000b2");

    private HttpServer servidor;
    private final AtomicReference<String> cuerpo = new AtomicReference<>("[]");
    private final AtomicReference<Integer> estado = new AtomicReference<>(200);
    private final AtomicReference<Long> demora = new AtomicReference<>(0L);
    private final List<String> pedidos = new CopyOnWriteArrayList<>();
    private RestClient.Builder constructor;
    private String url;

    @BeforeEach
    void levantar() throws IOException {
        servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        servidor.createContext("/", intercambio -> {
            pedidos.add(intercambio.getRequestURI() + " "
                    + intercambio.getRequestHeaders().getFirst("Authorization"));
            try {
                if (demora.get() > 0) Thread.sleep(demora.get());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            byte[] b = cuerpo.get().getBytes(StandardCharsets.UTF_8);
            intercambio.getResponseHeaders().add("Content-Type", "application/json");
            intercambio.sendResponseHeaders(estado.get(), b.length);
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

    private CalificacionesPorHttp cliente() {
        return new CalificacionesPorHttp(constructor, url, CredencialDeServicio.fija(TOKEN_DE_SERVICIO));
    }

    private static final String DOS =
            """
            [{"usuarioId":"%s","tieneHistorial":true,"puntaje":"712.40","modeloVersion":"v1",
              "calculadoEn":"2026-11-30T12:00:00Z","factores":[{"codigo":"PUNTUALIDAD","contribucion":"412.40"},
              {"codigo":"ANTIGUEDAD","contribucion":"300.00"}]},
             {"usuarioId":"%s","tieneHistorial":false,"puntaje":null,"modeloVersion":null,"calculadoEn":null,"factores":[]}]
            """
                    .formatted(ANA, BETO);

    @Test
    @DisplayName("correcto · con y sin historial, factores, por la ruta de servicio con el token de servicio")
    void correcto() {
        cuerpo.set(DOS);

        var r = cliente().de(List.of(ANA, BETO, ANA)).orElseThrow();

        assertThat(r.get(ANA).tieneHistorial()).isTrue();
        assertThat(r.get(ANA).puntaje()).isEqualByComparingTo(new BigDecimal("712.40"));
        assertThat(r.get(ANA).factores()).extracting(f -> f.codigo()).containsExactly("PUNTUALIDAD", "ANTIGUEDAD");
        assertThat(r.get(BETO).tieneHistorial()).isFalse();
        assertThat(r.get(BETO).puntaje()).isNull();
        assertThat(pedidos).hasSize(1);
        // Repetidos se piden una vez; el token es el de servicio, nunca el de la sesion.
        assertThat(pedidos.get(0))
                .startsWith("/reputacion/calificaciones/de-personas?usuarioId=" + ANA + "&usuarioId=" + BETO + " ")
                .endsWith("Bearer " + TOKEN_DE_SERVICIO);
    }

    @Test
    @DisplayName("limite · una demora mayor que el tiempo maximo de lectura es vacio, no una espera colgada")
    void demora() {
        cuerpo.set(DOS);
        demora.set(1500L);

        assertThat(cliente().de(List.of(ANA, BETO))).isEmpty();
    }

    @Test
    @DisplayName("invalido · 403 (no somos SERVICIO_GRUPOS) y 503 son vacio")
    void errores() {
        estado.set(403);
        assertThat(cliente().de(List.of(ANA))).isEmpty();
        estado.set(503);
        assertThat(cliente().de(List.of(ANA))).isEmpty();
    }

    @Test
    @DisplayName("invalido · cuerpo ilegible, puntaje que no es decimal o con historial sin puntaje es vacio")
    void ilegible() {
        cuerpo.set("{no es json");
        assertThat(cliente().de(List.of(ANA))).isEmpty();
        cuerpo.set("[{\"usuarioId\":\"" + ANA + "\",\"tieneHistorial\":true,\"puntaje\":\"setecientos\","
                + "\"modeloVersion\":\"v1\",\"calculadoEn\":\"2026-11-30T12:00:00Z\",\"factores\":[]}]");
        assertThat(cliente().de(List.of(ANA))).isEmpty();
        cuerpo.set("[{\"usuarioId\":\"" + ANA + "\",\"tieneHistorial\":true,\"factores\":[]}]");
        assertThat(cliente().de(List.of(ANA))).isEmpty();
    }

    @Test
    @DisplayName(
            "invalido · una respuesta sin alguien pedido, o con alguien que no se pidio, es vacio (nunca a medias)")
    void respuestaQueNoEsLaPregunta() {
        cuerpo.set(DOS);
        assertThat(cliente().de(List.of(ANA, BETO, UUID.randomUUID()))).isEmpty();
        assertThat(cliente().de(List.of(ANA))).isEmpty();
    }

    @Test
    @DisplayName("invalido · sin credencial de servicio no sale ninguna peticion")
    void sinCredencial() {
        var sinToken = new CalificacionesPorHttp(constructor, url, CredencialDeServicio.ninguna());

        assertThat(sinToken.de(List.of(ANA))).isEmpty();
        assertThat(pedidos).isEmpty();
    }

    @Test
    @DisplayName(
            "invalido · un factor con mas de dos decimales no es el contrato: vacio, y el inicio falla limpio (no 500)")
    void factorConTresDecimales() {
        cuerpo.set("[{\"usuarioId\":\"" + ANA + "\",\"tieneHistorial\":true,\"puntaje\":\"712.40\","
                + "\"modeloVersion\":\"v1\",\"calculadoEn\":\"2026-11-30T12:00:00Z\","
                + "\"factores\":[{\"codigo\":\"PUNTUALIDAD\",\"contribucion\":\"1.234\"}]}]");

        assertThat(cliente().de(List.of(ANA))).isEmpty();
    }
}
