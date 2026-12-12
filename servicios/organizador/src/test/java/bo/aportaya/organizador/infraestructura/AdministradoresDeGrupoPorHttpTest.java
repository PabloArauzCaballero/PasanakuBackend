package bo.aportaya.organizador.infraestructura;

import static org.assertj.core.api.Assertions.assertThat;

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
 * H1.S2.M3 (organizador) · la mitad CONSUMIDORA del pacto {@code organizador-grupos-administracion-del-grupo.json}: el adaptador real
 * contra un servidor HTTP local que sirve los ejemplos del pacto, en tres niveles (regla 65): correcto (administra),
 * limite (no administra, otro grupo, {@code esOrganizador} ausente) e invalido (5xx, 401, cuerpo ilegible, lento, caido:
 * vacio = falla cerrado). Y el pacto contra el OpenAPI REAL de grupos. Lo que NO prueba: el proceso real de grupos.
 */
class AdministradoresDeGrupoPorHttpTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final UUID MI_GRUPO = UUID.fromString("a2000000-0000-4000-8000-000000000001");
    private static final UUID GRUPO_SIN_ADMINISTRAR = UUID.fromString("a2000000-0000-4000-8000-000000000002");

    private HttpServer servidor;

    @AfterEach
    void apagar() {
        if (servidor != null) {
            servidor.stop(0);
            servidor = null;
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
                raiz("contratos/pactos/organizador-grupos-administracion-del-grupo.json"), StandardCharsets.UTF_8));
        for (JsonNode i : pacto.get("interacciones")) {
            if (id.equals(i.get("id").asText())) {
                return i;
            }
        }
        throw new IllegalStateException("sin interaccion " + id);
    }

    private String levantar(int estado, String cuerpo, long demoraMs) throws IOException {
        servidor = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        servidor.createContext("/grupos/participaciones", intercambio -> {
            try {
                if (demoraMs > 0) {
                    Thread.sleep(demoraMs);
                }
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
        return "http://127.0.0.1:" + servidor.getAddress().getPort();
    }

    private String levantar(int estado, String cuerpo) throws IOException {
        return levantar(estado, cuerpo, 0);
    }

    private static AdministradoresDeGrupoPorHttp adaptador(String url) {
        var fabrica = new SimpleClientHttpRequestFactory();
        fabrica.setConnectTimeout(500);
        fabrica.setReadTimeout(400);
        return new AdministradoresDeGrupoPorHttp(RestClient.builder().requestFactory(fabrica), url);
    }

    @Test
    @DisplayName("PACTO · correcto · administra: true solo para el grupo marcado esOrganizador")
    void administra() throws Exception {
        String url = levantar(
                200, interaccion("administra").get("respuesta").get("ejemplo").toString());

        assertThat(adaptador(url).administra(MI_GRUPO)).contains(true);
    }

    @Test
    @DisplayName(
            "PACTO · limite · participa pero no administra, o no participa del grupo: false (una respuesta, no una caida)")
    void noAdministra() throws Exception {
        String url = levantar(
                200, interaccion("administra").get("respuesta").get("ejemplo").toString());
        assertThat(adaptador(url).administra(GRUPO_SIN_ADMINISTRAR)).contains(false);
        assertThat(adaptador(url).administra(UUID.randomUUID())).contains(false);
        apagar();
        String vacia = levantar(
                200,
                interaccion("no-administra").get("respuesta").get("ejemplo").toString());
        assertThat(adaptador(vacia).administra(MI_GRUPO)).contains(false);
    }

    @Test
    @DisplayName("PACTO · limite · esOrganizador ausente o nulo NO es administrador (nunca se supone un «si»)")
    void esOrganizadorAusente() throws Exception {
        String sin = "[{\"grupoId\":\"" + MI_GRUPO + "\",\"participanteId\":\"" + UUID.randomUUID()
                + "\",\"estado\":\"ACTIVO\"}]";
        assertThat(adaptador(levantar(200, sin)).administra(MI_GRUPO)).contains(false);
        apagar();
        String nulo = "[{\"grupoId\":\"" + MI_GRUPO + "\",\"participanteId\":\"" + UUID.randomUUID()
                + "\",\"estado\":\"ACTIVO\",\"esOrganizador\":null}]";
        assertThat(adaptador(levantar(200, nulo)).administra(MI_GRUPO)).contains(false);
    }

    @Test
    @DisplayName(
            "PACTO · invalido · 500, 401, cuerpo ilegible, lento o grupos apagado: vacio (falla cerrado, nunca un «si»)")
    void noRespondio() throws Exception {
        assertThat(adaptador(levantar(500, "{}")).administra(MI_GRUPO)).isEmpty();
        apagar();
        assertThat(adaptador(levantar(401, "{}")).administra(MI_GRUPO)).isEmpty();
        apagar();
        assertThat(adaptador(levantar(200, "no es json")).administra(MI_GRUPO)).isEmpty();
        apagar();
        assertThat(adaptador(levantar(200, "[]", 1500)).administra(MI_GRUPO)).isEmpty();
        apagar();
        String url = levantar(200, "[]");
        apagar();
        assertThat(adaptador(url).administra(MI_GRUPO)).isEmpty();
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
        for (JsonNode campo : interaccion("administra").get("respuesta").get("campos")) {
            assertThat(esquema).as("Participacion.%s", campo.asText()).contains(campo.asText() + ":");
        }
    }
}
