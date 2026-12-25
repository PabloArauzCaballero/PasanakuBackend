package bo.aportaya.cumplimiento.infraestructura;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.cumplimiento.dominio.DevolucionDelReclamo.Estado;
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

/**
 * La mitad CONSUMIDORA de {@code contratos/pactos/cumplimiento-tarifas-devolucion-del-reclamo.json}: el adaptador real contra un
 * servidor HTTP de verdad que contesta los ejemplos del pacto, y tambien mal, tarde o nada.
 */
class DevolucionDelReclamoPorHttpTest {

    private static final ObjectMapper JSON = new ObjectMapper();

    private HttpServer servidor;
    private final AtomicReference<String> pedido = new AtomicReference<>();

    @AfterEach
    void apagar() {
        if (servidor != null) {
            servidor.stop(0);
        }
    }

    private static JsonNode interaccion(String id) throws IOException {
        Path p = Path.of("").toAbsolutePath();
        while (!Files.isDirectory(p.resolve("contratos/pactos"))) {
            p = p.getParent();
        }
        for (var i : JSON.readTree(p.resolve("contratos/pactos/cumplimiento-tarifas-devolucion-del-reclamo.json")
                        .toFile())
                .path("interacciones")) {
            if (id.equals(i.path("id").asText())) {
                return i;
            }
        }
        throw new IllegalArgumentException(id);
    }

    private DevolucionDelReclamoPorHttp contra(
            int estado, String cuerpo, long demoraMs, CredencialDeServicio credencial) throws IOException {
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
        return new DevolucionDelReclamoPorHttp(
                RestClient.builder().requestFactory(fabrica),
                "http://127.0.0.1:" + servidor.getAddress().getPort(),
                ConfiguracionDeCircuito.porOmision(),
                credencial);
    }

    private DevolucionDelReclamoPorHttp contra(int estado, String cuerpo) throws IOException {
        return contra(estado, cuerpo, 0, CredencialDeServicio.fija("token-de-servicio"));
    }

    private static UUID idDe(JsonNode i) {
        return UUID.fromString(i.at("/peticion/ruta").asText().split("/")[3]);
    }

    @Test
    @DisplayName("pacto · correcto y límite: lee de quién es, por cuánto y en qué estado; sin reclamo llega nulo")
    void pacto() throws Exception {
        for (String cual : new String[] {"de-un-reclamo", "sin-reclamo"}) {
            var i = interaccion(cual);
            var e = i.at("/respuesta/ejemplo");
            var r = contra(200, e.toString()).ver(idDe(i));
            assertThat(r.estado()).isEqualTo(Estado.HALLADA);
            assertThat(r.devolucion().reclamoId())
                    .isEqualTo(
                            e.path("reclamoId").isNull()
                                    ? null
                                    : UUID.fromString(e.path("reclamoId").asText()));
            assertThat(r.devolucion().usuarioId())
                    .hasToString(e.path("usuarioId").asText());
            assertThat(r.devolucion().monto())
                    .isEqualByComparingTo(e.at("/monto/monto").asText());
            assertThat(r.devolucion().estado()).isEqualTo(e.path("estado").asText());
            assertThat(pedido.get()).isEqualTo(i.at("/peticion/ruta").asText() + " Bearer token-de-servicio");
        }
        var no = interaccion("inexistente");
        assertThat(contra(422, no.at("/respuesta/ejemplo").toString())
                        .ver(idDe(no))
                        .estado())
                .isEqualTo(Estado.INEXISTENTE);
    }

    @Test
    @DisplayName(
            "rechaza dar por buena o por inexistente una respuesta que no entiende: 404, 5xx, otra devolución o sin forma")
    void noSePudo() throws Exception {
        var i = interaccion("de-un-reclamo");
        var id = idDe(i);
        String bien = i.at("/respuesta/ejemplo").toString();
        for (int estado : new int[] {401, 403, 404, 500, 503}) {
            assertThat(contra(estado, "{\"codigo\":\"AP-VAL-05\"}").ver(id).estado())
                    .as("%s", estado)
                    .isEqualTo(Estado.NO_DISPONIBLE);
        }
        for (String mal : new String[] {
            "{}",
            "[",
            bien.replace("18.00", "18"),
            bien.replace("BOB", "EUR"),
            bien.replace("\"reclamoId\"", "\"reclamo\""),
            bien.replace(id.toString(), UUID.randomUUID().toString()),
            bien.replace("d1840000-0000-4000-8000-0000000000b1", "nadie")
        }) {
            assertThat(contra(200, mal).ver(id).estado()).as(mal).isEqualTo(Estado.NO_DISPONIBLE);
        }
        assertThat(contra(422, "{\"codigo\":\"AP-OTRO-01\"}").ver(id).estado()).isEqualTo(Estado.NO_DISPONIBLE);
        assertThat(contra(200, bien, 900, CredencialDeServicio.fija("t"))
                        .ver(id)
                        .estado())
                .isEqualTo(Estado.NO_DISPONIBLE);
        var apagado = contra(200, bien);
        servidor.stop(0);
        assertThat(apagado.ver(id).estado()).isEqualTo(Estado.NO_DISPONIBLE);
    }
}
