package bo.aportaya.kyc.infraestructura.clientes;

import bo.aportaya.plataforma.web.clientes.ConfiguracionDeCircuito;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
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
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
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

/**
 * P-F6-2 · la consulta de titulares del lado de kyc (consumidor), contra el pacto
 * {@code contratos/pactos/kyc-identidad-titulares.json}: el cliente REAL ({@link IdentidadPorHttp}) contra un servidor
 * HTTP del JDK que responde lo que dice el pacto, y el pacto comparado con el {@code identidad.yaml} REAL (solo
 * lectura). Lo que NO esta cubierto: el proceso real de identidad respondiendo (H4.S3.M6).
 *
 * <p>Tres niveles: correcto (dos titulares; la credencial de servicio en {@code Authorization} y el token del operador
 * de la peticion en {@code Token-Del-Operador}); limite (un id sin cuenta no aparece); invalido (identidad rechaza el
 * pedido sin operador o con un operador no acreditado: {@code AP-CU01-13}; y sin un JWT en la peticion de kyc no sale
 * ningun pedido).
 */
class TitularesDeIdentidadPactoContratoTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String PACTO = "contratos/pactos/kyc-identidad-titulares.json";
    private static final String TOKEN_DEL_OPERADOR = "token-de-acceso-del-operador-sintetico";

    private record Visto(String autorizacion, String operador, String traza, String cuerpo) {}

    private HttpServer identidad;
    private JsonNode pacto;
    private final List<Visto> vistos = new CopyOnWriteArrayList<>();
    private volatile String forzada;

    private static Path raiz() {
        Path p = Path.of("").toAbsolutePath();
        while (p != null && !Files.isRegularFile(p.resolve(PACTO))) {
            p = p.getParent();
        }
        if (p == null) {
            throw new IllegalStateException("No se encontro " + PACTO);
        }
        return p;
    }

    @BeforeEach
    void levantar() throws IOException {
        pacto = JSON.readTree(Files.readString(raiz().resolve(PACTO), StandardCharsets.UTF_8));
        identidad = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        identidad.createContext("/", this::atender);
        identidad.start();
        Jwt jwt = Jwt.withTokenValue(TOKEN_DEL_OPERADOR)
                .header("alg", "RS256")
                .subject(UUID.randomUUID().toString())
                .claim("rol", "BACKOFFICE")
                .build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
    }

    @AfterEach
    void bajar() {
        identidad.stop(0);
        SecurityContextHolder.clearContext();
    }

    /** Responde la interaccion del pacto que corresponde: la forzada, o la de esos ids si trae operador. */
    private void atender(HttpExchange e) throws IOException {
        String cuerpoPedido = new String(e.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        String operador = e.getRequestHeaders().getFirst("Token-Del-Operador");
        vistos.add(new Visto(
                e.getRequestHeaders().getFirst("Authorization"),
                operador,
                e.getRequestHeaders().getFirst("X-Request-Id"),
                cuerpoPedido));
        JsonNode respuesta = null;
        if (forzada != null) {
            respuesta = interaccion(forzada).get("respuesta");
        } else if (operador == null) {
            respuesta = interaccion("sin-operador").get("respuesta");
        } else {
            JsonNode ids = JSON.readTree(cuerpoPedido).get("usuarioIds");
            for (JsonNode i : pacto.path("interacciones")) {
                JsonNode p = i.path("peticion");
                if (p.path("metodo").asText().equals(e.getRequestMethod())
                        && p.path("ruta").asText().equals(e.getRequestURI().getPath())
                        && p.at("/ejemplo/usuarioIds").equals(ids)) {
                    respuesta = i.get("respuesta");
                }
            }
        }
        int estado = respuesta == null ? 599 : respuesta.path("estado").asInt();
        byte[] raw = (respuesta == null ? "{}" : respuesta.get("ejemplo").toString()).getBytes(StandardCharsets.UTF_8);
        e.getResponseHeaders().add("Content-Type", "application/json");
        e.sendResponseHeaders(estado, raw.length);
        e.getResponseBody().write(raw);
        e.close();
    }

    private IdentidadPorHttp cliente() {
        return new IdentidadPorHttp(
                RestClient.builder(),
                "http://127.0.0.1:" + identidad.getAddress().getPort(),
                Duration.ofSeconds(2),
                ConfiguracionDeCircuito.porOmision(),
                CredencialDeServicio.fija("credencial-de-servicio-sintetica"));
    }

    private JsonNode interaccion(String id) {
        for (JsonNode i : pacto.path("interacciones")) {
            if (id.equals(i.path("id").asText())) {
                return i;
            }
        }
        throw new IllegalStateException("el pacto no tiene la interaccion " + id);
    }

    private static List<UUID> ids(JsonNode interaccion) {
        var ids = new java.util.ArrayList<UUID>();
        interaccion.at("/peticion/ejemplo/usuarioIds").forEach(id -> ids.add(UUID.fromString(id.asText())));
        return ids;
    }

    private static void esNoDisponible(Runnable llamada) {
        assertThatThrownBy(llamada::run).isInstanceOfSatisfying(ErrorDeNegocio.class, e -> assertThat(
                        e.codigo().valor())
                .isEqualTo("AP-CU01-13"));
    }

    @Test
    @DisplayName("pacto · correcto: dos titulares, pedidos con la credencial de SERVICIO y el token del operador de la"
            + " peticion, con la traza y los ids en el cuerpo")
    void dosTitulares() {
        JsonNode i = interaccion("dos-titulares");

        var titulares = cliente().de(ids(i));

        assertThat(titulares).containsOnlyKeys(ids(i));
        JsonNode primero = i.at("/respuesta/ejemplo/0");
        var ana = titulares.get(UUID.fromString(primero.path("usuarioId").asText()));
        assertThat(ana.nombres()).isEqualTo(primero.path("nombres").asText());
        assertThat(ana.correo()).isEqualTo(primero.path("correo").asText());
        assertThat(vistos).hasSize(1);
        Visto visto = vistos.get(0);
        assertThat(visto.autorizacion()).isEqualTo("Bearer credencial-de-servicio-sintetica");
        assertThat(visto.operador()).isEqualTo(TOKEN_DEL_OPERADOR);
        assertThat(visto.traza()).isNotBlank();
        for (JsonNode cabecera : i.at("/peticion/cabeceras")) {
            assertThat(cabecera.asText()).isIn("Authorization", "Token-Del-Operador", "X-Request-Id");
        }
    }

    @Test
    @DisplayName("pacto · limite: un id sin cuenta no aparece y no es un error")
    void idSinCuenta() {
        assertThat(cliente().de(ids(interaccion("id-sin-cuenta")))).isEmpty();
        assertThat(vistos).hasSize(1);
    }

    @Test
    @DisplayName("pacto · invalido: identidad responde 400 sin operador o 403 con uno no acreditado; kyc lo trata como"
            + " AP-CU01-13; y sin un JWT en la peticion de kyc no sale ningun pedido")
    void sinOperador() {
        for (String rechazo : List.of("sin-operador", "operador-no-acreditado")) {
            forzada = rechazo;
            esNoDisponible(() -> cliente().de(ids(interaccion(rechazo))));
        }
        forzada = null;
        int antes = vistos.size();

        SecurityContextHolder.clearContext();
        esNoDisponible(() -> cliente().de(ids(interaccion("dos-titulares"))));
        assertThat(vistos).as("sin operador no sale ningun pedido").hasSize(antes);
    }

    @Test
    @DisplayName("pacto · productor: identidad.yaml publica consultarTitulares con Token-Del-Operador obligatorio, los"
            + " campos del pacto y los 400 y 403 del contrato")
    @SuppressWarnings("unchecked")
    void elPactoEsElContratoDeIdentidad() throws IOException {
        Map<String, Object> spec;
        try (var entrada =
                Files.newInputStream(raiz().resolve("servicios/identidad/src/main/resources/openapi/identidad.yaml"))) {
            spec = new Yaml().load(entrada);
        }
        var rutas = (Map<String, Object>) spec.get("paths");
        var operacion =
                (Map<String, Object>) ((Map<String, Object>) rutas.get("/usuarios/titulares/consulta")).get("post");
        assertThat(operacion.get("operationId")).isEqualTo("consultarTitulares");

        var parametros = (List<Map<String, Object>>) operacion.get("parameters");
        assertThat(parametros).anySatisfy(p -> {
            assertThat(p.get("name")).isEqualTo("Token-Del-Operador");
            assertThat(p.get("in")).isEqualTo("header");
            assertThat(p.get("required")).isEqualTo(true);
        });
        var respuestas = (Map<String, Object>) operacion.get("responses");
        for (JsonNode i : pacto.path("interacciones")) {
            assertThat(respuestas).containsKey(i.at("/respuesta/estado").asText());
        }

        var esquemas = (Map<String, Object>) ((Map<String, Object>) spec.get("components")).get("schemas");
        Set<String> deTitular = propiedades(esquemas, "TitularDeExpediente");
        for (JsonNode titular : interaccion("dos-titulares").at("/respuesta/ejemplo")) {
            Set<String> campos = new HashSet<>();
            titular.fieldNames().forEachRemaining(campos::add);
            assertThat(deTitular).containsAll(campos);
        }
        assertThat(propiedades(esquemas, "ConsultaDeTitulares")).containsExactly("usuarioIds");
    }

    @SuppressWarnings("unchecked")
    private static Set<String> propiedades(Map<String, Object> esquemas, String nombre) {
        var esquema = (Map<String, Object>) esquemas.get(nombre);
        assertThat(esquema).as("esquema %s en identidad.yaml", nombre).isNotNull();
        return ((Map<String, Object>) esquema.get("properties")).keySet();
    }
}
