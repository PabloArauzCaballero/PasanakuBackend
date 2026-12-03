package bo.aportaya.grupos.infraestructura.clientes;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

/**
 * Pacto con {@code transparencia} (CU-137, ADR-059), LADO CONSUMIDOR y forma del productor. El cliente REAL
 * ({@link CalificacionesPorHttp}) contra un servidor HTTP del JDK que responde lo que dice
 * {@code contratos/pactos/grupos-transparencia-calificaciones.json}; y ese mismo archivo comparado con el OpenAPI REAL
 * de transparencia ({@code transparencia.yaml}, solo lectura). Lo que NO esta cubierto: el proceso real de
 * transparencia respondiendo. Datos sinteticos.
 */
class CalificacionesPorHttpPactoContratoTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String PACTO = "contratos/pactos/grupos-transparencia-calificaciones.json";
    private static final String TOKEN_DE_SERVICIO = "token-de-servicio-grupos";
    private static final UUID ANA = UUID.fromString("d1370000-0000-4000-8000-0000000000a1");
    private static final UUID BETO = UUID.fromString("d1370000-0000-4000-8000-0000000000b2");

    private HttpServer servidor;
    private JsonNode pacto;
    private final List<String> vistos = new CopyOnWriteArrayList<>();
    private volatile int estadoForzado = -1;

    private static Path raiz() {
        Path p = Path.of("").toAbsolutePath();
        while (p != null && !Files.isRegularFile(p.resolve(PACTO))) p = p.getParent();
        if (p == null) throw new IllegalStateException("No se encontro " + PACTO);
        return p;
    }

    private static String resolver(String t) {
        return t.replace("{ana}", ANA.toString()).replace("{beto}", BETO.toString());
    }

    @BeforeEach
    void levantar() throws IOException {
        pacto = JSON.readTree(Files.readString(raiz().resolve(PACTO), StandardCharsets.UTF_8));
        servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        servidor.createContext("/", this::atender);
        servidor.start();
    }

    @AfterEach
    void bajar() {
        servidor.stop(0);
    }

    private void atender(HttpExchange e) throws IOException {
        String uri = e.getRequestURI().toString();
        vistos.add(
                e.getRequestMethod() + " " + uri + " " + e.getRequestHeaders().getFirst("Authorization"));
        int estado = 599;
        String cuerpo = "[]";
        for (JsonNode i : pacto.path("interacciones")) {
            JsonNode p = i.path("peticion");
            if ("SERVICIO_GRUPOS".equals(p.path("identidad").asText())
                    && resolver(p.path("ruta").asText()).equals(uri)) {
                estado = i.path("respuesta").path("estado").asInt();
                cuerpo = resolver(i.path("respuesta").path("ejemplo").toString());
            }
        }
        if (estadoForzado > 0) estado = estadoForzado;
        byte[] raw = cuerpo.getBytes(StandardCharsets.UTF_8);
        e.getResponseHeaders().add("Content-Type", "application/json");
        e.sendResponseHeaders(estado, raw.length);
        e.getResponseBody().write(raw);
        e.close();
    }

    private CalificacionesPorHttp cliente() {
        return new CalificacionesPorHttp(
                RestClient.builder(),
                "http://127.0.0.1:" + servidor.getAddress().getPort(),
                CredencialDeServicio.fija(TOKEN_DE_SERVICIO));
    }

    @Test
    @DisplayName("pacto · correcto: el cliente real pide con el token de servicio y entiende con y sin historial")
    void conYSinHistorial() {
        var r = cliente().de(List.of(ANA, BETO)).orElseThrow();

        assertThat(r.get(ANA).tieneHistorial()).isTrue();
        assertThat(r.get(ANA).puntaje()).isEqualByComparingTo("712.40");
        assertThat(r.get(BETO).tieneHistorial()).isFalse();
        assertThat(vistos)
                .containsExactly("GET /reputacion/calificaciones/de-personas?usuarioId=" + ANA + "&usuarioId=" + BETO
                        + " Bearer " + TOKEN_DE_SERVICIO);
    }

    @Test
    @DisplayName("pacto · invalido: el 403 que da transparencia a quien no es SERVICIO_GRUPOS es sin dato")
    void prohibidoEsSinDato() {
        estadoForzado = pacto.path("interacciones")
                .get(1)
                .path("respuesta")
                .path("estado")
                .asInt();
        assertThat(estadoForzado).isEqualTo(403);

        assertThat(cliente().de(List.of(ANA))).isEmpty();
    }

    @Test
    @DisplayName(
            "pacto · productor: transparencia.yaml publica la operacion de solo servicio con los campos que el pacto asume")
    void transparenciaPublicaLaOperacion() throws IOException {
        String yaml = Files.readString(
                        raiz().resolve("servicios/transparencia/src/main/resources/openapi/transparencia.yaml"),
                        StandardCharsets.UTF_8)
                .replace("\r\n", "\n");
        int desde = yaml.indexOf("  /reputacion/calificaciones/de-personas:\n");
        assertThat(desde).as("la ruta esta publicada").isGreaterThan(0);
        String ruta = yaml.substring(desde, yaml.indexOf("\n  /", desde + 1));
        assertThat(ruta)
                .contains(
                        "get:",
                        "operationId: consultarCalificacionesParaOrden",
                        "'200':",
                        "'403':",
                        "[CONTRATO · SOLO SERVICIO]",
                        "maxItems: 60");
        int esquema = yaml.indexOf("    CalificacionParaOrden:\n");
        assertThat(esquema).as("el esquema esta publicado").isGreaterThan(0);
        String cuerpo = yaml.substring(esquema, yaml.indexOf("\n    FactorDeCalificacion:", esquema));
        for (JsonNode campo :
                pacto.path("interacciones").get(0).path("respuesta").path("campos")) {
            assertThat(cuerpo).as("campo " + campo.asText()).contains("        " + campo.asText() + ":");
        }
        assertThat(cuerpo).contains("required: [usuarioId, tieneHistorial, factores]");
    }
}
