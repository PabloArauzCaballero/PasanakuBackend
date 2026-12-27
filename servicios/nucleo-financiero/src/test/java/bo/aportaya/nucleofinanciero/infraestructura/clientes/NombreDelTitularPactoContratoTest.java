package bo.aportaya.nucleofinanciero.infraestructura.clientes;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.web.clientes.ConfiguracionDeCircuito;
import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.client.RestClient;
import org.yaml.snakeyaml.Yaml;

/** CU-15 · el cliente real contra un servidor HTTP que contesta el pacto, y el pacto contra el contrato de identidad. */
class NombreDelTitularPactoContratoTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String PACTO = "contratos/pactos/nucleo-financiero-identidad-nombre-del-titular.json";
    private static final String RUTA = "/usuarios/titulares/nombre";
    private static final UUID ANA = UUID.fromString("e1500000-0000-4000-8000-000000000011");

    private record Visto(String autorizacion, String operador, String ruta, String cuerpo) {}

    private final List<Visto> vistos = new CopyOnWriteArrayList<>();
    private HttpServer identidad;
    private JsonNode pacto;
    private volatile int estadoForzado;
    private volatile String cuerpoForzado;
    private volatile boolean colgado;

    private static Path raiz() {
        Path p = Path.of("").toAbsolutePath();
        while (p != null && !Files.isRegularFile(p.resolve(PACTO))) {
            p = p.getParent();
        }
        return p;
    }

    @BeforeEach
    void levantar() throws IOException {
        pacto = JSON.readTree(Files.readString(raiz().resolve(PACTO)));
        identidad = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        identidad.createContext("/", this::atender);
        identidad.start();
        var jwt = Jwt.withTokenValue("token-de-la-persona")
                .header("alg", "RS256")
                .subject(ANA.toString())
                .build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
    }

    @AfterEach
    void bajar() {
        identidad.stop(0);
        SecurityContextHolder.clearContext();
    }

    private void atender(HttpExchange e) throws IOException {
        String cuerpo = new String(e.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        vistos.add(new Visto(
                e.getRequestHeaders().getFirst("Authorization"),
                e.getRequestHeaders().getFirst("Token-Del-Operador"),
                e.getRequestURI().toString(),
                cuerpo));
        if (colgado) {
            return;
        }
        int estado = estadoForzado;
        String respuesta = cuerpoForzado;
        for (JsonNode i : pacto.path("interacciones")) {
            if (estadoForzado == 0 && i.at("/peticion/ejemplo").equals(JSON.readTree(cuerpo))) {
                estado = i.at("/respuesta/estado").asInt();
                respuesta = i.at("/respuesta/ejemplo").isMissingNode()
                        ? ""
                        : i.at("/respuesta/ejemplo").toString();
            }
        }
        byte[] crudo = respuesta.getBytes(StandardCharsets.UTF_8);
        e.getResponseHeaders().add("Content-Type", "application/json");
        e.sendResponseHeaders(estado, crudo.length == 0 ? -1 : crudo.length);
        e.getResponseBody().write(crudo);
        e.close();
    }

    private NombreDelTitularPorHttp cliente(String credencial) {
        return new NombreDelTitularPorHttp(
                RestClient.builder(),
                "http://127.0.0.1:" + identidad.getAddress().getPort(),
                Duration.ofMillis(500),
                ConfiguracionDeCircuito.porOmision(),
                CredencialDeServicio.fija(credencial));
    }

    private void contesta(int estado, String cuerpo) {
        estadoForzado = estado;
        cuerpoForzado = cuerpo;
    }

    @Test
    @DisplayName("pacto · correcto: firma nucleo, viaja quien pidio y el identificador no va en la ruta")
    void elNombre() {
        assertThat(cliente("servicio").de(ANA)).contains("Ana Sintética");
        assertThat(vistos)
                .containsExactly(
                        new Visto("Bearer servicio", "token-de-la-persona", RUTA, "{\"usuarioId\":\"" + ANA + "\"}"));
    }

    @Test
    @DisplayName("pacto · limite: una persona sin cuenta, o con el nombre vacio, es «sin nombre»")
    void sinCuenta() {
        assertThat(cliente("servicio").de(UUID.fromString("e1500000-0000-4000-8000-000000000099")))
                .isEmpty();
        contesta(200, "{\"usuarioId\":\"" + ANA + "\",\"nombreCompleto\":\"  \"}");
        assertThat(cliente("servicio").de(ANA)).isEmpty();
    }

    @Test
    @DisplayName("pacto · invalido: rechazo, error, cuerpo ilegible, nombre de OTRA persona o identidad colgada")
    void loQueNoVale() {
        assertThat(cliente("servicio").de(UUID.fromString("e1500000-0000-4000-8000-000000000012")))
                .isEmpty();
        contesta(500, "{}");
        assertThat(cliente("servicio").de(ANA)).isEmpty();
        contesta(200, "<html>");
        assertThat(cliente("servicio").de(ANA)).isEmpty();
        contesta(200, "{\"usuarioId\":\"" + UUID.randomUUID() + "\",\"nombreCompleto\":\"Otra Persona\"}");
        assertThat(cliente("servicio").de(ANA)).isEmpty();
        colgado = true;
        assertThat(cliente("servicio").de(ANA)).isEmpty();
    }

    @Test
    @DisplayName("pacto · invalido: sin cuenta de servicio o sin sesion no sale ningun pedido")
    void sinCredencial() {
        assertThat(cliente("").de(ANA)).isEmpty();
        SecurityContextHolder.clearContext();
        assertThat(cliente("servicio").de(ANA)).isEmpty();
        assertThat(vistos).isEmpty();
    }

    @Test
    @SuppressWarnings("unchecked")
    @DisplayName("pacto · el contrato de identidad ofrece la ruta, y su respuesta no trae nada mas que el nombre")
    void contraElContrato() throws IOException {
        Map<String, Object> contrato = new Yaml()
                .load(Files.readString(
                        raiz().resolve("servicios/identidad/src/main/resources/openapi/identidad.yaml")));
        assertThat((Map<String, Object>) contrato.get("paths")).containsKey(RUTA);
        var esquemas = (Map<String, Object>) ((Map<String, Object>) contrato.get("components")).get("schemas");
        var nombre = (Map<String, Object>) esquemas.get("NombreDelTitular");
        assertThat(((Map<String, Object>) nombre.get("properties")).keySet())
                .containsExactlyInAnyOrder("usuarioId", "nombreCompleto");
        assertThat(nombre.get("additionalProperties")).isEqualTo(false);
    }
}
