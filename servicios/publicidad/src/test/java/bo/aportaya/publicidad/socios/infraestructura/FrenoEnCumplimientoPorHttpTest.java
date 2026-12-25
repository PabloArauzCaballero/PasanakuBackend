package bo.aportaya.publicidad.socios.infraestructura;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.web.clientes.ConfiguracionDeCircuito;
import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import bo.aportaya.publicidad.socios.dominio.FrenoEnCumplimiento.Respuesta;
import com.sun.net.httpserver.HttpServer;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

/** E7 · {@code consultarFrenoDeContraparte} de cumplimiento contra un servidor HTTP de verdad, en tres niveles. */
class FrenoEnCumplimientoPorHttpTest {

    private static final UUID SOCIO = UUID.fromString("eeeeeeee-0000-4000-8000-000000000061");
    private static final Duration TOPE = Duration.ofMillis(300);

    private final AtomicReference<String> autorizacion = new AtomicReference<>();
    private final AtomicInteger pedidos = new AtomicInteger();
    private final CountDownLatch soltar = new CountDownLatch(1);
    private volatile int estado = 200;
    private volatile String cuerpo = "{}";
    private volatile boolean lento;
    private HttpServer servidor;
    private FrenoEnCumplimientoPorHttp adaptador;

    @BeforeEach
    void levantar() throws Exception {
        servidor = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        servidor.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        servidor.createContext("/cribados/contrapartes/" + SOCIO + "/freno", x -> {
            pedidos.incrementAndGet();
            autorizacion.set(x.getRequestHeaders().getFirst("Authorization"));
            if (lento) {
                esperar();
            }
            byte[] b = cuerpo.getBytes(StandardCharsets.UTF_8);
            x.getResponseHeaders().add("Content-Type", "application/json");
            x.sendResponseHeaders(estado, b.length);
            x.getResponseBody().write(b);
            x.close();
        });
        servidor.start();
        adaptador = hacia("http://127.0.0.1:" + servidor.getAddress().getPort(), "token-de-servicio");
    }

    private void esperar() {
        try {
            soltar.await(5, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    @AfterEach
    void apagar() {
        soltar.countDown();
        servidor.stop(0);
    }

    private static FrenoEnCumplimientoPorHttp hacia(String url, String token) {
        return new FrenoEnCumplimientoPorHttp(
                RestClient.builder(),
                url,
                TOPE,
                ConfiguracionDeCircuito.porOmision(),
                CredencialDeServicio.fija(token));
    }

    private static String json(UUID socio, String frenado) {
        return "{\"referenciaId\":\"" + socio + "\",\"frenado\":" + frenado + "}";
    }

    @Test
    @DisplayName("correcto: lee si está frenado con la identidad del servicio, y pregunta cada vez")
    void correcto() {
        cuerpo = json(SOCIO, "false");
        assertThat(adaptador.de(SOCIO)).isEqualTo(Respuesta.LIBRE);
        cuerpo = json(SOCIO, "true");
        assertThat(adaptador.de(SOCIO)).as("no guarda el «libre» de recien").isEqualTo(Respuesta.FRENADO);
        assertThat(pedidos).hasValue(2);
        assertThat(autorizacion.get()).isEqualTo("Bearer token-de-servicio");
    }

    @Test
    @DisplayName("límite: si tarda más que el tope no se sabe, y no se queda esperando")
    void lento() {
        cuerpo = json(SOCIO, "false");
        lento = true;
        long antes = System.nanoTime();
        assertThat(adaptador.de(SOCIO)).isEqualTo(Respuesta.SIN_SABER);
        assertThat(Duration.ofNanos(System.nanoTime() - antes)).isLessThan(Duration.ofSeconds(3));
    }

    @Test
    @DisplayName(
            "inválido: respuesta de otro negocio, sin booleano, 403, 404, 500, ilegible o apagado → no se sabe, nunca «libre»")
    void sinSaber() {
        for (String malo : new String[] {
            json(UUID.randomUUID(), "false"), json(SOCIO, "null"), json(SOCIO, "\"false\""), "{}", "<html>"
        }) {
            cuerpo = malo;
            assertThat(adaptador.de(SOCIO)).as(malo).isEqualTo(Respuesta.SIN_SABER);
        }
        cuerpo = json(SOCIO, "false");
        for (int malo : new int[] {403, 404, 500, 503}) {
            estado = malo;
            assertThat(adaptador.de(SOCIO)).as("HTTP " + malo).isEqualTo(Respuesta.SIN_SABER);
        }
        assertThat(hacia("http://127.0.0.1:1", "token-de-servicio").de(SOCIO)).isEqualTo(Respuesta.SIN_SABER);
    }
}
