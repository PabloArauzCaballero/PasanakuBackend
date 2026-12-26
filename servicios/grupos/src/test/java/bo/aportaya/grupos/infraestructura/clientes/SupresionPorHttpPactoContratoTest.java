package bo.aportaya.grupos.infraestructura.clientes;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

/**
 * Pacto con {@code notificaciones} (CU-69), LADO CONSUMIDOR: el cliente REAL pide lo que dice {@code
 * contratos/pactos/grupos-notificaciones-supresion.json} y entiende sus respuestas. El productor lo cumple en {@code
 * SupresionPactoWebTest}, con el mismo archivo. Datos sinteticos.
 */
class SupresionPorHttpPactoContratoTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String PACTO = "contratos/pactos/grupos-notificaciones-supresion.json";

    private static JsonNode interaccion(String id) throws Exception {
        Path p = Path.of("").toAbsolutePath();
        while (p != null && !Files.isRegularFile(p.resolve(PACTO))) p = p.getParent();
        assertThat(p).as("no se encontro " + PACTO).isNotNull();
        var pacto = JSON.readTree(Files.readString(p.resolve(PACTO), StandardCharsets.UTF_8));
        for (JsonNode i : pacto.path("interacciones"))
            if (id.equals(i.path("id").asText())) return i;
        throw new AssertionError("el pacto no tiene la interaccion " + id);
    }

    private record Visto(String peticion, JsonNode cuerpo) {}

    private static java.util.Optional<Boolean> preguntar(JsonNode peticion, JsonNode respuesta, List<Visto> vistos)
            throws Exception {
        var servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        servidor.createContext("/", e -> {
            vistos.add(new Visto(
                    e.getRequestMethod() + " " + e.getRequestURI() + " "
                            + e.getRequestHeaders().getFirst("Authorization"),
                    JSON.readTree(e.getRequestBody())));
            byte[] raw = respuesta.path("ejemplo").toString().getBytes(StandardCharsets.UTF_8);
            e.getResponseHeaders().add("Content-Type", "application/json");
            e.sendResponseHeaders(respuesta.path("estado").asInt(), raw.length);
            e.getResponseBody().write(raw);
            e.close();
        });
        servidor.start();
        try {
            String url = "http://127.0.0.1:" + servidor.getAddress().getPort();
            var cliente = new HechosPorHttp(
                    RestClient.builder(),
                    url,
                    url,
                    url,
                    url,
                    url,
                    url,
                    url,
                    CredencialDeServicio.fija("token-de-servicio"));
            var cuerpo = peticion.path("cuerpo");
            return cliente.contactoSuprimidoSiResponde(
                    cuerpo.path("identificador").asText(),
                    cuerpo.path("categoria").asText(),
                    UUID.fromString(cuerpo.path("quienInvitaId").asText("d3020000-0000-4000-8000-0000000000a1")));
        } finally {
            servidor.stop(0);
        }
    }

    @Test
    @DisplayName("pacto · correcto: pregunta con la cuenta de servicio, dice quien invita y entiende la respuesta")
    void preguntaComoDiceElPacto() throws Exception {
        var pactada = interaccion("pregunta-el-servicio");
        var vistos = new CopyOnWriteArrayList<Visto>();

        assertThat(preguntar(pactada.path("peticion"), pactada.path("respuesta"), vistos))
                .contains(false);

        assertThat(vistos).hasSize(1);
        assertThat(vistos.get(0).peticion())
                .isEqualTo("POST " + pactada.path("peticion").path("ruta").asText() + " Bearer token-de-servicio");
        assertThat(vistos.get(0).cuerpo()).isEqualTo(pactada.path("peticion").path("cuerpo"));
    }

    @Test
    @DisplayName("pacto · invalido: el 403 que recibe una persona es «no se sabe», nunca «no esta suprimido»")
    void el403NoSeLeeComoPermiso() throws Exception {
        var pactada = interaccion("pregunta-una-persona");
        assertThat(preguntar(pactada.path("peticion"), pactada.path("respuesta"), new CopyOnWriteArrayList<>()))
                .isEmpty();
    }
}
