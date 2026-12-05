package bo.aportaya.organizador.infraestructura;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.organizador.dominio.DiligenciasReforzadas.Comprobacion;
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
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;
import org.yaml.snakeyaml.Yaml;

/**
 * R-UIF-09 (H4.S3.M4) · la mitad CONSUMIDORA del pacto {@code contratos/pactos/organizador-kyc-diligencia-reforzada.json}:
 * el cliente REAL ({@link KycPorHttp}) contra un servidor HTTP del JDK que responde lo que dice el pacto, y el pacto
 * comparado con el {@code kyc.yaml} REAL (solo lectura). Lo que NO esta cubierto: el proceso real de kyc (H4.S3.M6).
 *
 * <p>Tres niveles: correcto (aprobada y propia, pedida con la credencial de SERVICIO y la traza, ids en el cuerpo);
 * limite (de otra persona, pendiente, inexistente: se leen tal cual y no sirven); invalido (403, 5xx, cuerpo fuera del
 * contrato, kyc caido o sin credencial: AP-CU90-07, y sin credencial no sale ningun pedido).
 */
class DiligenciaReforzadaPactoContratoTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String PACTO = "contratos/pactos/organizador-kyc-diligencia-reforzada.json";

    private record Visto(String autorizacion, String traza, String cuerpo) {}

    private HttpServer kyc;
    private JsonNode pacto;
    private final List<Visto> vistos = new CopyOnWriteArrayList<>();
    private volatile String forzada;
    private volatile int estadoForzado;
    private volatile String cuerpoForzado;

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
        kyc = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        kyc.createContext("/", this::atender);
        kyc.start();
    }

    @AfterEach
    void bajar() {
        kyc.stop(0);
    }

    /** Responde la interaccion del pacto cuyo cuerpo coincide, o la forzada. */
    private void atender(HttpExchange e) throws IOException {
        String cuerpoPedido = new String(e.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        vistos.add(new Visto(
                e.getRequestHeaders().getFirst("Authorization"),
                e.getRequestHeaders().getFirst("X-Request-Id"),
                cuerpoPedido));
        int estado;
        String salida;
        if (cuerpoForzado != null) {
            estado = estadoForzado;
            salida = cuerpoForzado;
        } else {
            JsonNode respuesta = null;
            if (forzada != null) {
                respuesta = interaccion(forzada).get("respuesta");
            } else {
                JsonNode pedido = JSON.readTree(cuerpoPedido);
                for (JsonNode i : pacto.path("interacciones")) {
                    JsonNode p = i.path("peticion");
                    if (p.path("metodo").asText().equals(e.getRequestMethod())
                            && p.path("ruta").asText().equals(e.getRequestURI().getPath())
                            && "SERVICIO_ORGANIZADOR".equals(p.path("identidad").asText())
                            && p.get("ejemplo").equals(pedido)) {
                        respuesta = i.get("respuesta");
                    }
                }
            }
            estado = respuesta == null ? 599 : respuesta.path("estado").asInt();
            salida = respuesta == null ? "{}" : respuesta.get("ejemplo").toString();
        }
        byte[] raw = salida.getBytes(StandardCharsets.UTF_8);
        e.getResponseHeaders().add("Content-Type", "application/json");
        e.sendResponseHeaders(estado, raw.length);
        e.getResponseBody().write(raw);
        e.close();
    }

    private KycPorHttp cliente(CredencialDeServicio credencial) {
        return new KycPorHttp(
                RestClient.builder(),
                "http://127.0.0.1:" + kyc.getAddress().getPort(),
                Duration.ofSeconds(2),
                ConfiguracionDeCircuito.porOmision(),
                credencial);
    }

    private KycPorHttp cliente() {
        return cliente(CredencialDeServicio.fija("credencial-de-servicio-sintetica"));
    }

    private JsonNode interaccion(String id) {
        for (JsonNode i : pacto.path("interacciones")) {
            if (id.equals(i.path("id").asText())) {
                return i;
            }
        }
        throw new IllegalStateException("el pacto no tiene la interaccion " + id);
    }

    private Comprobacion comprobar(String id) {
        JsonNode p = interaccion(id).at("/peticion/ejemplo");
        return cliente()
                .comprobar(
                        UUID.fromString(p.path("verificacionId").asText()),
                        UUID.fromString(p.path("usuarioId").asText()));
    }

    private static void esNoDisponible(Runnable llamada) {
        assertThatThrownBy(llamada::run).isInstanceOfSatisfying(ErrorDeNegocio.class, e -> assertThat(
                        e.codigo().valor())
                .isEqualTo("AP-CU90-07"));
    }

    @Test
    @DisplayName("pacto · correcto: aprobada y propia, pedida con la credencial de SERVICIO, la traza y los dos ids en"
            + " el cuerpo")
    void aprobadaPropia() throws IOException {
        Comprobacion c = comprobar("aprobada-propia");

        assertThat(c.sirve()).isTrue();
        assertThat(c.nivel()).isEqualTo("AVANZADO");
        assertThat(vistos).hasSize(1);
        Visto visto = vistos.get(0);
        assertThat(visto.autorizacion()).isEqualTo("Bearer credencial-de-servicio-sintetica");
        assertThat(visto.traza()).isNotBlank();
        assertThat(JSON.readTree(visto.cuerpo()))
                .isEqualTo(interaccion("aprobada-propia").at("/peticion/ejemplo"));
    }

    @Test
    @DisplayName("pacto · limite: de otra persona, pendiente o inexistente se leen tal cual y ninguna sirve")
    void noSirven() {
        Comprobacion ajena = comprobar("de-otra-persona");
        assertThat(ajena.existe()).isTrue();
        assertThat(ajena.delTitular()).isFalse();
        assertThat(ajena.sirve()).isFalse();

        assertThat(comprobar("pendiente").sirve()).isFalse();

        Comprobacion inexistente = comprobar("inexistente");
        assertThat(inexistente.existe()).isFalse();
        assertThat(inexistente.nivel()).isNull();
        assertThat(inexistente.sirve()).isFalse();
    }

    @Test
    @DisplayName(
            "pacto · invalido: 403, 5xx, un cuerpo fuera del contrato o kyc caido son AP-CU90-07; sin credencial no"
                    + " sale ningun pedido")
    void fallaCerrado() {
        forzada = "otra-identidad";
        esNoDisponible(() -> comprobar("aprobada-propia"));
        forzada = null;

        for (var caso : List.of(
                Map.entry(503, "{}"),
                Map.entry(200, "{\"existe\":true}"),
                Map.entry(200, "{\"existe\":true,\"aprobada\":true,\"delTitular\":true,\"nivel\":\"MAXIMO\"}"),
                Map.entry(200, "no es json"))) {
            estadoForzado = caso.getKey();
            cuerpoForzado = caso.getValue();
            esNoDisponible(() -> comprobar("aprobada-propia"));
        }
        cuerpoForzado = null;

        int antes = vistos.size();
        esNoDisponible(() -> cliente(CredencialDeServicio.ninguna()).comprobar(UUID.randomUUID(), UUID.randomUUID()));
        assertThat(vistos).as("sin credencial no sale ningun pedido").hasSize(antes);

        // kyc caido: nadie escucha en ese puerto (conexion rechazada).
        var caido = new KycPorHttp(
                RestClient.builder(),
                "http://127.0.0.1:1",
                Duration.ofSeconds(2),
                ConfiguracionDeCircuito.porOmision(),
                CredencialDeServicio.fija("credencial-de-servicio-sintetica"));
        esNoDisponible(() -> caido.comprobar(UUID.randomUUID(), UUID.randomUUID()));
    }

    @Test
    @DisplayName("pacto · productor: kyc.yaml publica comprobarDiligenciaReforzada con los campos del pacto y los"
            + " estados que el pacto usa")
    @SuppressWarnings("unchecked")
    void elPactoEsElContratoDeKyc() throws IOException {
        Map<String, Object> spec;
        try (var entrada = Files.newInputStream(raiz().resolve("servicios/kyc/src/main/resources/openapi/kyc.yaml"))) {
            spec = new Yaml().load(entrada);
        }
        var rutas = (Map<String, Object>) spec.get("paths");
        var operacion = (Map<String, Object>)
                ((Map<String, Object>) rutas.get("/kyc/diligencias-reforzadas/comprobacion")).get("post");
        assertThat(operacion.get("operationId")).isEqualTo("comprobarDiligenciaReforzada");
        var respuestas = (Map<String, Object>) operacion.get("responses");
        for (JsonNode i : pacto.path("interacciones")) {
            assertThat(respuestas).containsKey(i.at("/respuesta/estado").asText());
        }
        var esquemas = (Map<String, Object>) ((Map<String, Object>) spec.get("components")).get("schemas");
        var entrada = (Map<String, Object>)
                ((Map<String, Object>) esquemas.get("ConsultaDeDiligenciaReforzada")).get("properties");
        assertThat(entrada.keySet()).containsExactlyInAnyOrder("verificacionId", "usuarioId");
        var salida =
                (Map<String, Object>) ((Map<String, Object>) esquemas.get("DiligenciaReforzada")).get("properties");
        for (JsonNode i : pacto.path("interacciones")) {
            if (i.at("/respuesta/estado").asInt() == 200) {
                i.at("/respuesta/ejemplo").fieldNames().forEachRemaining(campo -> assertThat(salida)
                        .containsKey(campo));
            }
        }
    }
}
