package bo.aportaya.tarifas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.ServicioNoDisponible;
import bo.aportaya.tarifas.infraestructura.DiasSinCotizacionPorHttp;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

/** El consumidor del pacto tarifas-cumplimiento contra un servidor doble: correcto, limite e invalido. */
class DiasSinCotizacionPorHttpTest {

    private HttpServer servidor;
    private int estado;
    private String cuerpo;
    private DiasSinCotizacionPorHttp cliente;

    @BeforeEach
    void levantar() throws IOException {
        servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        servidor.createContext("/uif/operaciones/sin-cotizacion", pedido -> {
            byte[] bytes = cuerpo.getBytes(StandardCharsets.UTF_8);
            pedido.getResponseHeaders().add("Content-Type", "application/json");
            pedido.sendResponseHeaders(estado, bytes.length);
            pedido.getResponseBody().write(bytes);
            pedido.close();
        });
        servidor.start();
        cliente = new DiasSinCotizacionPorHttp(
                RestClient.builder(),
                "http://127.0.0.1:" + servidor.getAddress().getPort());
    }

    @AfterEach
    void bajar() {
        servidor.stop(0);
    }

    @Test
    @DisplayName("lee los dias, y ningun dia no es lo mismo que no saber")
    void correcto() {
        responder(200, "{\"total\":2,\"dias\":[{\"fecha\":\"2026-01-10\",\"cuantas\":2}]}");
        assertThat(cliente.pendientes()).contains(Set.of(LocalDate.of(2026, 1, 10)));
        responder(200, "{\"total\":0,\"dias\":[]}");
        assertThat(cliente.pendientes()).contains(Set.of());
    }

    @Test
    @DisplayName("rechazo o cuerpo fuera de contrato es «no se sabe»; un 5xx es servicio no disponible")
    void invalido() {
        responder(403, "{}");
        assertThat(cliente.pendientes()).isEmpty();
        responder(200, "{\"total\":1}");
        assertThat(cliente.pendientes()).isEmpty();
        responder(200, "{\"dias\":[{\"fecha\":\"ayer\"}]}");
        assertThat(cliente.pendientes()).isEmpty();
        responder(500, "{}");
        assertThatThrownBy(cliente::pendientes).isInstanceOf(ServicioNoDisponible.class);
    }

    private void responder(int como, String que) {
        estado = como;
        cuerpo = que;
    }
}
