package bo.aportaya.aportes.infraestructura.clientes;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.web.clientes.ConfiguracionDeCircuito;
import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/** La mitad CONSUMIDORA de {@code contratos/pactos/aportes-grupos-titular-de-la-cuota.json}, contra un servidor HTTP de verdad. */
class TitularDeLaCuotaPorHttpTest {

    private HttpServer servidor;
    private final AtomicReference<String> pedido = new AtomicReference<>();

    @AfterEach
    void apagar() {
        if (servidor != null) {
            servidor.stop(0);
        }
    }

    private static JsonNode interaccion(int cual) throws IOException {
        Path p = Path.of("").toAbsolutePath();
        while (!Files.isDirectory(p.resolve("contratos/pactos"))) {
            p = p.getParent();
        }
        return new ObjectMapper()
                .readTree(p.resolve("contratos/pactos/aportes-grupos-titular-de-la-cuota.json")
                        .toFile())
                .path("interacciones")
                .path(cual);
    }

    private TitularDeLaCuotaPorHttp contra(int estado, String cuerpo) throws IOException {
        apagar();
        servidor = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        servidor.createContext("/", x -> {
            pedido.set(x.getRequestURI() + " " + x.getRequestHeaders().getFirst("Authorization"));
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
        return new TitularDeLaCuotaPorHttp(
                RestClient.builder().requestFactory(fabrica),
                "http://127.0.0.1:" + servidor.getAddress().getPort(),
                ConfiguracionDeCircuito.porOmision(),
                CredencialDeServicio.fija("token-de-servicio"));
    }

    @Test
    @DisplayName(
            "pacto · con la identidad de servicio lee de quien es; inexistente, otro participante, 403, 5xx o caido es vacio")
    void pacto() throws Exception {
        var i = interaccion(0);
        String ruta = i.at("/peticion/ruta").asText();
        UUID participante = UUID.fromString(ruta.split("/")[3]);
        String bien = i.at("/respuesta/ejemplo").toString();

        assertThat(contra(200, bien).usuarioDe(participante))
                .contains(UUID.fromString(i.at("/respuesta/ejemplo/usuarioId").asText()));
        assertThat(pedido.get()).isEqualTo(ruta + " Bearer token-de-servicio");

        assertThat(contra(interaccion(1).at("/respuesta/estado").asInt(), "").usuarioDe(participante))
                .isEmpty();
        for (int estado : new int[] {401, 403, 500, 503}) {
            assertThat(contra(estado, "{}").usuarioDe(participante)).isEmpty();
        }
        for (String mal : new String[] {
            "{}", "[", bien.replace(participante.toString(), UUID.randomUUID().toString())
        }) {
            assertThat(contra(200, mal).usuarioDe(participante)).isEmpty();
        }
        var caido = contra(200, bien);
        servidor.stop(0);
        assertThat(caido.usuarioDe(participante)).isEmpty();
    }
}
