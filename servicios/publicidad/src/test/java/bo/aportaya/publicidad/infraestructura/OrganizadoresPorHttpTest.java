package bo.aportaya.publicidad.infraestructura;

import static io.github.resilience4j.circuitbreaker.CircuitBreaker.State.OPEN;
import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import bo.aportaya.publicidad.dominio.Organizadores.Estado;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * H4.S5.M3 · el adaptador real hacia {@code organizador} contra un servidor HTTP de verdad, en los tres niveles del
 * contrato {@code consultarEstadoDeOrganizador} y con el dueno apagado. El JSON es el de
 * {@code EstadoDeOrganizadoresWebTest} del lado productor. Todo lo que no es respuesta valida es NO_DISPONIBLE.
 */
class OrganizadoresPorHttpTest {

    private static final UUID ORGANIZADOR = UUID.fromString("b8000000-0000-4000-8000-0000000000a1");
    private static final UUID USUARIO = UUID.fromString("b8000000-0000-4000-8000-0000000000a2");
    private static final CredencialDeServicio SERVICIO = CredencialDeServicio.fija("token-de-servicio-publicidad");
    private static final String VALIDO =
            "{\"organizadorId\":\"" + ORGANIZADOR + "\",\"usuarioId\":\"" + USUARIO + "\",\"estado\":\"HABILITADO\"}";

    private HttpServer servidor;
    private final AtomicReference<String> autorizacion = new AtomicReference<>();
    private final AtomicInteger peticiones = new AtomicInteger();

    @AfterEach
    void apagar() {
        if (servidor != null) {
            servidor.stop(0);
            servidor = null;
        }
    }

    private OrganizadoresPorHttp contra(
            int estado, String cuerpo, long demoraMs, CredencialDeServicio credencial, ConfiguracionDeCircuito circuito)
            throws IOException {
        apagar();
        servidor = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        servidor.createContext("/estado-de-organizadores/", intercambio -> {
            peticiones.incrementAndGet();
            autorizacion.set(intercambio.getRequestHeaders().getFirst("Authorization"));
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
        var fabrica = new SimpleClientHttpRequestFactory();
        fabrica.setConnectTimeout(500);
        fabrica.setReadTimeout(400);
        return new OrganizadoresPorHttp(
                RestClient.builder().requestFactory(fabrica),
                "http://127.0.0.1:" + servidor.getAddress().getPort(),
                circuito,
                credencial);
    }

    private OrganizadoresPorHttp contra(int estado, String cuerpo) throws IOException {
        return contra(estado, cuerpo, 0, SERVICIO, ConfiguracionDeCircuito.porOmision());
    }

    @Test
    @DisplayName("CORRECTO · estado y usuario titular, con la identidad de SERVICIO_PUBLICIDAD")
    void correcto() throws Exception {
        var respuesta = contra(200, VALIDO).consultar(ORGANIZADOR);

        assertThat(respuesta.estado()).isEqualTo(Estado.LEIDO);
        assertThat(respuesta.organizador().usuarioId()).isEqualTo(USUARIO);
        assertThat(respuesta.organizador().habilitado()).isTrue();
        assertThat(autorizacion.get()).isEqualTo("Bearer token-de-servicio-publicidad");
    }

    @Test
    @DisplayName("LIMITE · SUSPENDIDO se lee (no habilitado); 404 es INEXISTENTE")
    void limites() throws Exception {
        var suspendido = contra(200, VALIDO.replace("HABILITADO", "SUSPENDIDO")).consultar(ORGANIZADOR);
        assertThat(suspendido.estado()).isEqualTo(Estado.LEIDO);
        assertThat(suspendido.organizador().habilitado()).isFalse();

        assertThat(contra(404, "").consultar(ORGANIZADOR).estado()).isEqualTo(Estado.INEXISTENTE);
    }

    @Test
    @DisplayName(
            "INVALIDO · 401, 403, 500, JSON roto, estado desconocido, otro organizador, usuario no UUID, timeout, sin credencial → NO_DISPONIBLE")
    void invalidos() throws Exception {
        for (int codigo : List.of(401, 403, 500, 503)) {
            assertThat(contra(codigo, "{}").consultar(ORGANIZADOR).estado())
                    .as("HTTP %s", codigo)
                    .isEqualTo(Estado.NO_DISPONIBLE);
        }
        for (String malo : List.of(
                "no es json",
                VALIDO.replace("HABILITADO", "CASI_HABILITADO"),
                VALIDO.replace(ORGANIZADOR.toString(), "b8000000-0000-4000-8000-0000000000ff"),
                VALIDO.replace(USUARIO.toString(), "x"))) {
            assertThat(contra(200, malo).consultar(ORGANIZADOR).estado())
                    .as(malo)
                    .isEqualTo(Estado.NO_DISPONIBLE);
        }
        assertThat(contra(200, VALIDO, 1500, SERVICIO, ConfiguracionDeCircuito.porOmision())
                        .consultar(ORGANIZADOR)
                        .estado())
                .isEqualTo(Estado.NO_DISPONIBLE);
        peticiones.set(0);
        assertThat(contra(200, VALIDO, 0, CredencialDeServicio.ninguna(), ConfiguracionDeCircuito.porOmision())
                        .consultar(ORGANIZADOR)
                        .estado())
                .isEqualTo(Estado.NO_DISPONIBLE);
        assertThat(peticiones.get()).isZero();
    }

    @Test
    @DisplayName("CAIDA · con organizador apagado → NO_DISPONIBLE; tras la ventana el circuito abre")
    void caida() throws Exception {
        var adaptador = contra(200, VALIDO, 0, SERVICIO, new ConfiguracionDeCircuito(4, 50, Duration.ofSeconds(30), 1));
        assertThat(adaptador.consultar(ORGANIZADOR).estado()).isEqualTo(Estado.LEIDO);
        servidor.stop(0);
        servidor = null;
        for (int i = 0; i < 4; i++) {
            assertThat(adaptador.consultar(ORGANIZADOR).estado()).isEqualTo(Estado.NO_DISPONIBLE);
        }
        assertThat(adaptador.estadoDelCircuito()).isEqualTo(OPEN);
    }
}
