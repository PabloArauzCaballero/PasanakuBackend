package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.aportes.aplicacion.CasoDeOrigen.Origen;
import bo.aportaya.aportes.infraestructura.clientes.CasoDeOrigenPorHttp;
import bo.aportaya.plataforma.web.clientes.ConfiguracionDeCircuito;
import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/** El adaptador real contra un servidor HTTP de verdad que contesta bien, mal, tarde o nada. */
class CasoDeOrigenPorHttpTest {

    private static final UUID CASO = UUID.fromString("f0000000-0000-4000-8000-000000000002");
    private static final UUID PERSONA = UUID.fromString("f0000000-0000-4000-8000-000000000003");

    private HttpServer servidor;
    private final AtomicReference<String> pedido = new AtomicReference<>();

    @AfterEach
    void apagar() {
        if (servidor != null) {
            servidor.stop(0);
        }
    }

    private CasoDeOrigenPorHttp contra(int estado, String cuerpo, long demoraMs) throws IOException {
        apagar();
        servidor = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        servidor.createContext("/", x -> {
            pedido.set(x.getRequestURI() + " " + x.getRequestHeaders().getFirst("Authorization"));
            try {
                Thread.sleep(demoraMs);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            byte[] bytes = cuerpo.getBytes(StandardCharsets.UTF_8);
            x.getResponseHeaders().add("Content-Type", "application/json");
            x.sendResponseHeaders(estado, bytes.length == 0 ? -1 : bytes.length);
            x.getResponseBody().write(bytes);
            x.close();
        });
        servidor.start();
        var fabrica = new SimpleClientHttpRequestFactory();
        fabrica.setConnectTimeout(500);
        fabrica.setReadTimeout(400);
        String url = "http://127.0.0.1:" + servidor.getAddress().getPort();
        return new CasoDeOrigenPorHttp(
                RestClient.builder().requestFactory(fabrica),
                url,
                url,
                ConfiguracionDeCircuito.porOmision(),
                CredencialDeServicio.fija("token-de-servicio"));
    }

    @Test
    @DisplayName("correcto · pregunta al dueño de cada clase de caso, con el token de servicio")
    void cadaDueno() throws IOException {
        assertThat(contra(200, "{\"propio\":true}", 0).esDe(new Origen("RECLAMO", CASO), PERSONA))
                .contains(true);
        assertThat(pedido.get()).isEqualTo("/reclamos/" + CASO + "/titular/" + PERSONA + " Bearer token-de-servicio");
        assertThat(contra(200, "{\"propio\":false}", 0).esDe(new Origen("TICKET", CASO), PERSONA))
                .contains(false);
        assertThat(pedido.get())
                .isEqualTo("/conversaciones/tickets-de-soporte/" + CASO + "/titular/" + PERSONA
                        + " Bearer token-de-servicio");
    }

    @Test
    @DisplayName("límite e inválido · tarde, 4xx, 5xx o sin forma es «no contestó», nunca un sí")
    void noSePudo() throws IOException {
        var origen = new Origen("RECLAMO", CASO);
        assertThat(contra(200, "{\"propio\":true}", 900).esDe(origen, PERSONA)).isEqualTo(Optional.empty());
        for (int estado : new int[] {401, 403, 404, 500}) {
            assertThat(contra(estado, "{}", 0).esDe(origen, PERSONA)).isEmpty();
        }
        for (String malo : new String[] {"{}", "{\"propio\":\"true\"}", "[]", ""}) {
            assertThat(contra(200, malo, 0).esDe(origen, PERSONA)).as(malo).isEmpty();
        }
    }
}
