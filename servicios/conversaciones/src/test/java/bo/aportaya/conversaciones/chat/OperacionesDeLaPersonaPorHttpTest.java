package bo.aportaya.conversaciones.chat;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.conversaciones.infraestructura.clientes.ClientesDelChat;
import bo.aportaya.conversaciones.infraestructura.clientes.OperacionesDeLaPersonaPorHttp;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

/** El adaptador REAL contra un servidor HTTP local que hace de los tres duenos (regla 65): los tres niveles y la caida. */
class OperacionesDeLaPersonaPorHttpTest {

    private static final UUID PERSONA = UUID.randomUUID();
    private static final UUID CUENTA = UUID.randomUUID();
    private static final UUID SUYA = UUID.randomUUID();

    private HttpServer servidor;
    private final Map<String, String> cuerpos = new HashMap<>();
    private final List<String> pedidos = Collections.synchronizedList(new ArrayList<>());
    private volatile int estadoSiFalta = 422;
    private volatile long demoraMs;

    @BeforeEach
    void levantar() throws Exception {
        servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        servidor.createContext("/", x -> {
            String ruta = x.getRequestURI().toString();
            pedidos.add(x.getRequestHeaders().getFirst("Authorization") + " " + ruta);
            try {
                Thread.sleep(demoraMs);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            byte[] c = cuerpos.getOrDefault(ruta, "{}").getBytes(StandardCharsets.UTF_8);
            x.getResponseHeaders().add("Content-Type", "application/json");
            x.sendResponseHeaders(cuerpos.containsKey(ruta) ? 200 : estadoSiFalta, c.length);
            x.getResponseBody().write(c);
            x.close();
        });
        servidor.start();
    }

    @AfterEach
    void bajar() {
        servidor.stop(0);
    }

    private OperacionesDeLaPersonaPorHttp adaptador(Optional<String> token) {
        String url = "http://127.0.0.1:" + servidor.getAddress().getPort();
        return new OperacionesDeLaPersonaPorHttp(
                RestClient.builder(),
                Map.of("nucleo-financiero", url, "grupos", url, "publicidad", url),
                Duration.ofMillis(300),
                ClientesDelChat.circuito(4, 50, Duration.ofSeconds(30)),
                () -> token,
                new OperacionesDeLaPersonaPorHttp.Paginas(100, 50));
    }

    @Test
    @DisplayName("correcto: cada operacion se confirma con las lecturas propias de su dueno y el token de la persona")
    void confirma() {
        cuerpos.put("/billetera/cuentas/propia?moneda=USD", "{\"cuentaId\":\"" + CUENTA + "\"}");
        cuerpos.put(
                "/billetera/" + CUENTA + "/movimientos?limite=100", "{\"movimientos\":[{\"id\":\"" + SUYA + "\"}]}");
        cuerpos.put("/grupos/" + SUYA + "/integrantes/" + PERSONA + "/comparte", "{\"comparten\":true}");
        cuerpos.put("/publicidad/compras/mias?limite=50", "{\"items\":[{\"compraId\":\"" + SUYA + "\"}]}");
        var o = adaptador(Optional.of("t"));
        for (String tipo : List.of("MOVIMIENTO", "GRUPO", "COMPRA")) {
            assertThat(o.confirma(tipo, SUYA, PERSONA)).as(tipo).isTrue();
        }
        assertThat(pedidos).allMatch(p -> p.startsWith("Bearer t "));
    }

    @Test
    @DisplayName("limite: sin billetera, sin compras o con otra operacion no se confirma")
    void noEsta() {
        cuerpos.put("/publicidad/compras/mias?limite=50", "{\"items\":[]}");
        cuerpos.put("/billetera/cuentas/propia?moneda=BOB", "{\"cuentaId\":\"" + CUENTA + "\"}");
        cuerpos.put("/billetera/" + CUENTA + "/movimientos?limite=100", "{}");
        var o = adaptador(Optional.of("t"));
        for (String tipo : List.of("MOVIMIENTO", "GRUPO", "COMPRA", "OTRA")) {
            assertThat(o.confirma(tipo, SUYA, PERSONA)).as(tipo).isFalse();
        }
    }

    @Test
    @DisplayName("limite: cuatro lecturas lentas pero vivas no se suman: hay un tope para todas juntas")
    void topeTotal() {
        for (String moneda : List.of("BOB", "USD")) {
            cuerpos.put("/billetera/cuentas/propia?moneda=" + moneda, "{\"cuentaId\":\"" + CUENTA + "\"}");
        }
        cuerpos.put("/billetera/" + CUENTA + "/movimientos?limite=100", "{\"movimientos\":[]}");
        demoraMs = 250;
        long antes = System.nanoTime();
        assertThat(adaptador(Optional.of("t")).confirma("MOVIMIENTO", SUYA, PERSONA))
                .isFalse();
        assertThat(Duration.ofNanos(System.nanoTime() - antes)).isLessThan(Duration.ofMillis(850));
        assertThat(pedidos).hasSizeLessThan(4);
    }

    @Test
    @DisplayName("limite: que a una persona no la dejen (401, 403 o 429) no le cierra el paso a las demas")
    void unaPersonaNoCierraElCircuito() {
        var adaptador = adaptador(Optional.of("token"));
        UUID grupo = UUID.randomUUID();
        for (int estado : new int[] {401, 403, 429}) {
            estadoSiFalta = estado;
            for (int i = 0; i < 4; i++) {
                assertThat(adaptador.confirma("GRUPO", UUID.randomUUID(), PERSONA))
                        .isFalse();
            }
        }
        cuerpos.put("/grupos/" + grupo + "/integrantes/" + PERSONA + "/comparte", "{\"comparten\":true}");
        assertThat(adaptador.confirma("GRUPO", grupo, PERSONA)).isTrue();
    }

    @Test
    @DisplayName("invalido: dueno caido, lento o sin token no se confirma, y el circuito deja de llamarlo")
    void caido() {
        assertThat(adaptador(Optional.empty()).confirma("COMPRA", SUYA, PERSONA))
                .isFalse();
        demoraMs = 900;
        long antes = System.nanoTime();
        assertThat(adaptador(Optional.of("t")).confirma("MOVIMIENTO", SUYA, PERSONA))
                .isFalse();
        assertThat(Duration.ofNanos(System.nanoTime() - antes)).isLessThan(Duration.ofMillis(850));
        demoraMs = 0;
        estadoSiFalta = 500;
        pedidos.clear();
        var o = adaptador(Optional.of("t"));
        for (int i = 0; i < 8; i++) {
            assertThat(o.confirma("COMPRA", SUYA, PERSONA)).isFalse();
        }
        assertThat(pedidos).hasSize(4);
    }
}
