package bo.aportaya.entregas.infraestructura;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.entregas.dominio.puertos.ParticipacionEnGrupo;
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
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * B-34 · la mitad CONSUMIDORA del pacto {@code grupos-entregas-participaciones.json}: el adaptador real contra un
 * servidor HTTP local que sirve los ejemplos del pacto, en tres niveles, y la caida de grupos ejercitada de verdad
 * (servidor apagado, 5xx, cuerpo ilegible). Y el pacto contra el OpenAPI REAL de grupos.
 */
class ParticipacionPorHttpTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final UUID GRUPO = UUID.fromString("a1000000-0000-4000-8000-000000000001");
    private static final UUID MI_PARTICIPACION = UUID.fromString("a1000000-0000-4000-8000-0000000000aa");

    private HttpServer servidor;

    @AfterEach
    void apagar() {
        if (servidor != null) {
            servidor.stop(0);
        }
    }

    private static Path raiz(String archivo) {
        Path p = Path.of("").toAbsolutePath();
        while (p != null && !Files.isRegularFile(p.resolve(archivo))) {
            p = p.getParent();
        }
        assertThat(p).as("existe %s", archivo).isNotNull();
        return p.resolve(archivo);
    }

    private static JsonNode interaccion(String id) throws IOException {
        var pacto = JSON.readTree(Files.readString(
                raiz("contratos/pactos/grupos-entregas-participaciones.json"), StandardCharsets.UTF_8));
        for (JsonNode i : pacto.get("interacciones")) {
            if (id.equals(i.get("id").asText())) {
                return i;
            }
        }
        throw new IllegalStateException("sin interaccion " + id);
    }

    private String levantar(int estado, String cuerpo) throws IOException {
        servidor = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        servidor.createContext("/grupos/participaciones", intercambio -> {
            byte[] bytes = cuerpo.getBytes(StandardCharsets.UTF_8);
            intercambio.getResponseHeaders().add("Content-Type", "application/json");
            intercambio.sendResponseHeaders(estado, bytes.length == 0 ? -1 : bytes.length);
            if (bytes.length > 0) {
                intercambio.getResponseBody().write(bytes);
            }
            intercambio.close();
        });
        servidor.start();
        return "http://127.0.0.1:" + servidor.getAddress().getPort();
    }

    private static ParticipacionPorHttp adaptador(String url) {
        var fabrica = new SimpleClientHttpRequestFactory();
        fabrica.setConnectTimeout(500);
        fabrica.setReadTimeout(400);
        return new ParticipacionPorHttp(RestClient.builder().requestFactory(fabrica), url);
    }

    @Test
    @DisplayName("PACTO · correcto · integra: devuelve SU participacion en ese grupo, no la de otro grupo")
    void integra() throws Exception {
        String url = levantar(
                200, interaccion("integra").get("respuesta").get("ejemplo").toString());

        var r = adaptador(url).deQuienConsulta(GRUPO);

        assertThat(r).contains(new ParticipacionEnGrupo.Respuesta(true, MI_PARTICIPACION));
    }

    @Test
    @DisplayName("PACTO · limite · lista vacia o sin ese grupo: no integra (una respuesta, no una caida)")
    void noIntegra() throws Exception {
        String url = levantar(
                200, interaccion("no-integra").get("respuesta").get("ejemplo").toString());
        assertThat(adaptador(url).deQuienConsulta(GRUPO)).contains(ParticipacionEnGrupo.Respuesta.noIntegra());
        apagar();
        String otra = levantar(
                200, interaccion("integra").get("respuesta").get("ejemplo").toString());
        assertThat(adaptador(otra).deQuienConsulta(UUID.randomUUID()))
                .contains(ParticipacionEnGrupo.Respuesta.noIntegra());
    }

    @Test
    @DisplayName("PACTO · invalido · 500, 401, cuerpo ilegible o grupos apagado: vacio (falla cerrado)")
    void noRespondio() throws Exception {
        assertThat(adaptador(levantar(500, "{}")).deQuienConsulta(GRUPO)).isEmpty();
        apagar();
        assertThat(adaptador(levantar(401, "{}")).deQuienConsulta(GRUPO)).isEmpty();
        apagar();
        assertThat(adaptador(levantar(200, "no es json")).deQuienConsulta(GRUPO))
                .isEmpty();
        apagar();
        String url = levantar(200, "[]");
        apagar();
        servidor = null;
        assertThat(adaptador(url).deQuienConsulta(GRUPO)).isEmpty();
    }

    @Test
    @DisplayName(
            "PACTO · los campos que usa el consumidor existen en el OpenAPI REAL de grupos (listarMisParticipaciones)")
    void pactoContraElProductor() throws Exception {
        String grupos = Files.readString(
                raiz("servicios/grupos/src/main/resources/openapi/grupos.yaml"), StandardCharsets.UTF_8);
        assertThat(grupos).contains("/grupos/participaciones:").contains("operationId: listarMisParticipaciones");
        int i = grupos.indexOf("    Participacion:");
        String esquema = grupos.substring(i, grupos.indexOf("\n    SolicitudDeIngreso:", i));
        for (JsonNode campo : interaccion("integra").get("respuesta").get("campos")) {
            assertThat(esquema).as("Participacion.%s", campo.asText()).contains(campo.asText() + ":");
        }
        assertThat(esquema).contains("required: [grupoId, participanteId, estado]");
    }
}
