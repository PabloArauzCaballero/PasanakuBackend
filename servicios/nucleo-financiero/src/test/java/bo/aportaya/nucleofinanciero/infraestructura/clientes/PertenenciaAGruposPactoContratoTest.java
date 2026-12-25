package bo.aportaya.nucleofinanciero.infraestructura.clientes;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.web.clientes.ConfiguracionDeCircuito;
import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

/**
 * La mitad CONSUMIDORA de {@code contratos/pactos/nucleo-financiero-grupos-pertenencia.json} (condicion 105): el cliente REAL
 * contra un servidor local que contesta los ejemplos del pacto. La productora la prueban {@code PertenenciaAlGrupoWebTest} y
 * {@code PertenenciaAlGrupoRepositorioTest} en `grupos`.
 */
class PertenenciaAGruposPactoContratoTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final UUID GRUPO = UUID.fromString("d1050000-0000-4000-8000-000000000001");
    private static final UUID PERSONA = UUID.fromString("d1050000-0000-4000-8000-000000000002");

    private final AtomicInteger pedidos = new AtomicInteger();
    private final AtomicReference<String> pedido = new AtomicReference<>();
    private HttpServer servidor;
    private volatile int estado = 200;
    private volatile String cuerpo = "{}";

    @BeforeEach
    void encender() throws IOException {
        servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        servidor.createContext("/", http -> {
            pedidos.incrementAndGet();
            pedido.set(http.getRequestMethod() + " " + http.getRequestURI() + " "
                    + http.getRequestHeaders().getFirst("Authorization"));
            byte[] bytes = cuerpo.getBytes(StandardCharsets.UTF_8);
            http.getResponseHeaders().add("Content-Type", "application/json");
            http.sendResponseHeaders(estado, bytes.length == 0 ? -1 : bytes.length);
            try (var salida = http.getResponseBody()) {
                salida.write(bytes);
            }
        });
        servidor.start();
    }

    @AfterEach
    void apagar() {
        servidor.stop(0);
    }

    private PertenenciaAGruposPorHttp cliente(CredencialDeServicio credencial) {
        return new PertenenciaAGruposPorHttp(
                RestClient.builder(),
                "http://127.0.0.1:" + servidor.getAddress().getPort(),
                Duration.ofSeconds(1),
                ConfiguracionDeCircuito.porOmision(),
                credencial);
    }

    private PertenenciaAGruposPorHttp cliente() {
        return cliente(CredencialDeServicio.fija("token-de-servicio"));
    }

    private static String leer(String archivo) throws IOException {
        Path p = Path.of("").toAbsolutePath();
        while (p != null && !Files.isRegularFile(p.resolve(archivo))) {
            p = p.getParent();
        }
        assertThat(p).as("existe %s", archivo).isNotNull();
        return Files.readString(p.resolve(archivo), StandardCharsets.UTF_8);
    }

    private static JsonNode respuesta(String id) throws IOException {
        for (JsonNode i : JSON.readTree(leer("contratos/pactos/nucleo-financiero-grupos-pertenencia.json"))
                .get("interacciones")) {
            if (id.equals(i.get("id").asText())) {
                return i.get("respuesta");
            }
        }
        throw new IllegalStateException("sin interaccion " + id);
    }

    private void contesta(String interaccion) throws IOException {
        JsonNode r = respuesta(interaccion);
        estado = r.get("estado").asInt();
        cuerpo = r.has("ejemplo") ? r.get("ejemplo").toString() : "";
    }

    @Test
    @DisplayName("correcto · pertenece y no pertenece, con la identidad de servicio y la ruta del pacto")
    void correcto() throws Exception {
        contesta("pertenece");
        assertThat(cliente().pertenece(GRUPO, PERSONA)).contains(true);
        assertThat(pedido.get())
                .isEqualTo("GET /grupos/" + GRUPO + "/personas/" + PERSONA + "/pertenencia Bearer token-de-servicio");

        contesta("no-pertenece");
        assertThat(cliente().pertenece(GRUPO, PERSONA)).contains(false);
    }

    @Test
    @DisplayName("limite · grupo inexistente, o una respuesta sobre otra persona: no se sabe")
    void limite() throws Exception {
        contesta("grupo-inexistente");
        assertThat(cliente().pertenece(GRUPO, PERSONA)).isEmpty();

        contesta("otra-persona");
        assertThat(cliente().pertenece(GRUPO, PERSONA)).isEmpty();
    }

    @Test
    @DisplayName("invalido · 500, 403, cuerpo ilegible, sin el dato, o apagado: no se sabe; sin credencial no pregunta")
    void invalido() throws Exception {
        for (int malo : new int[] {500, 403}) {
            estado = malo;
            assertThat(cliente().pertenece(GRUPO, PERSONA)).isEmpty();
        }
        estado = 200;
        cuerpo = "no es json";
        assertThat(cliente().pertenece(GRUPO, PERSONA)).isEmpty();
        cuerpo = "{\"grupoId\":\"" + GRUPO + "\",\"usuarioId\":\"" + PERSONA + "\"}";
        assertThat(cliente().pertenece(GRUPO, PERSONA)).isEmpty();

        int antes = pedidos.get();
        assertThat(cliente(CredencialDeServicio.ninguna()).pertenece(GRUPO, PERSONA))
                .isEmpty();
        assertThat(pedidos.get()).isEqualTo(antes);

        var apagado = cliente();
        servidor.stop(0);
        assertThat(apagado.pertenece(GRUPO, PERSONA)).isEmpty();
    }

    @Test
    @DisplayName("pacto · los campos que se leen existen en el OpenAPI REAL de grupos")
    void contraElContrato() throws Exception {
        String grupos = leer("servicios/grupos/src/main/resources/openapi/grupos.yaml");
        assertThat(grupos)
                .contains("/grupos/{grupoId}/personas/{usuarioId}/pertenencia:")
                .contains("operationId: consultarPertenencia");
        int i = grupos.indexOf("    PertenenciaAlGrupo:");
        String esquema = grupos.substring(i, grupos.indexOf("\n    CreadorDeGrupo:", i));
        for (JsonNode campo : respuesta("pertenece").get("campos")) {
            assertThat(esquema).contains(campo.asText() + ":");
        }
    }
}
