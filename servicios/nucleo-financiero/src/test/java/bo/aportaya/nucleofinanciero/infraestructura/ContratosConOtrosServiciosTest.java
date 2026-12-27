package bo.aportaya.nucleofinanciero.infraestructura;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.nucleofinanciero.infraestructura.clientes.HechosPorHttp;
import bo.aportaya.plataforma.dominio.Moneda;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.client.RestClient;

/**
 * Prueba de contrato del CONSUMIDOR de {@code aportes} (lo comprometido en pozos), en tres niveles (regla 65):
 * correcto, limite e invalido, comparado ademas con su OpenAPI real (solo lectura). El consumidor de la oferta de
 * {@code entregas} se retiro con la cesion de turnos (D-L2-1).
 */
class ContratosConOtrosServiciosTest {

    private HttpServer server;
    private final AtomicInteger estado = new AtomicInteger(200);
    private final AtomicReference<String> cuerpo = new AtomicReference<>("{}");
    private final AtomicReference<String> ruta = new AtomicReference<>();
    /** El de la sesion: aportes contesta por el. */
    private final UUID usuario = UUID.randomUUID();

    private HechosPorHttp hechos;

    @BeforeEach
    void iniciar() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            ruta.set(exchange.getRequestURI().getPath());
            byte[] raw = cuerpo.get().getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(estado.get(), raw.length);
            try (var salida = exchange.getResponseBody()) {
                salida.write(raw);
            }
        });
        server.start();
        SecurityContextHolder.getContext()
                .setAuthentication(new JwtAuthenticationToken(Jwt.withTokenValue("t")
                        .header("alg", "none")
                        .subject(usuario.toString())
                        .build()));
        String url = "http://127.0.0.1:" + server.getAddress().getPort();
        hechos = new HechosPorHttp(clienteEstricto(), url, url);
    }

    /** El JSON de produccion rechaza un campo que no conoce; el de {@code RestClient.builder()} a secas lo tapa. */
    private static RestClient.Builder clienteEstricto() {
        var json =
                new ObjectMapper().findAndRegisterModules().enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);
        return RestClient.builder().messageConverters(c -> {
            c.clear();
            c.add(new MappingJackson2HttpMessageConverter(json));
        });
    }

    @AfterEach
    void cerrar() {
        SecurityContextHolder.clearContext();
        server.stop(0);
    }

    private static final String COMPROMISOS =
            """
            {"obligacionesAbiertas":2,"campoNuevoQueNoConozco":true,
             "porMoneda":[{"moneda":"BOB","deudaVigente":"300.00","porAportar":"1200.00","otroCampo":1}]}
            """;

    @Test
    @DisplayName("contrato aportes: mis compromisos trae deudaVigente, porAportar y moneda como el OpenAPI de aportes")
    void aportesPublicaLosCamposQueSeLeen() throws IOException {
        Path actual = Path.of("").toAbsolutePath();
        while (actual != null
                && !Files.isRegularFile(actual.resolve("servicios/aportes/src/main/resources/openapi/aportes.yaml"))) {
            actual = actual.getParent();
        }
        String yaml = Files.readString(
                actual.resolve("servicios/aportes/src/main/resources/openapi/aportes.yaml"), StandardCharsets.UTF_8);
        String bloque = yaml.substring(yaml.indexOf("    MisCompromisos:"));
        bloque = bloque.substring(0, bloque.indexOf("    EstadoDelParticipante:"));
        assertThat(bloque).contains("deudaVigente:", "porAportar:", "moneda:", "obligacionesAbiertas:");
        assertThat(bloque)
                .contains(
                        "required: [obligacionesAbiertas, porMoneda]", "required: [moneda, deudaVigente, porAportar]");
    }

    @Test
    @DisplayName("correcto: lo comprometido es deudaVigente mas porAportar, y un campo desconocido no rompe la lectura")
    void comprometidoCorrecto() {
        cuerpo.set(COMPROMISOS);
        var comprometido = hechos.comprometidoEnPozos(usuario, Moneda.BOB);
        assertThat(comprometido).isPresent();
        assertThat(comprometido.get().toString()).isEqualTo("1500.00");
        // Una llamada, sin decir de quien: lo dice el token.
        assertThat(ruta.get()).isEqualTo("/aportes/mis-compromisos");
    }

    @Test
    @DisplayName("limite: sin deuda ni por aportar es cero, que es distinto de no saber")
    void comprometidoCero() {
        cuerpo.set("{\"obligacionesAbiertas\":0,\"porMoneda\":[]}");
        assertThat(hechos.comprometidoEnPozos(usuario, Moneda.BOB).orElseThrow().esCero())
                .isTrue();
    }

    @Test
    @DisplayName("invalido: otra moneda, 404, 500, cuerpo ilegible o importe mal formado dan vacio (nunca cero)")
    void comprometidoInvalido() {
        cuerpo.set(COMPROMISOS);
        assertThat(hechos.comprometidoEnPozos(usuario, Moneda.USD)).isEmpty();
        for (int codigo : new int[] {404, 500}) {
            estado.set(codigo);
            assertThat(hechos.comprometidoEnPozos(usuario, Moneda.BOB)).isEmpty();
        }
        estado.set(200);
        cuerpo.set("esto no es json");
        assertThat(hechos.comprometidoEnPozos(usuario, Moneda.BOB)).isEmpty();
        cuerpo.set(
                "{\"obligacionesAbiertas\":1,\"porMoneda\":[{\"deudaVigente\":\"abc\",\"porAportar\":\"1.001\",\"moneda\":\"BOB\"}]}");
        assertThat(hechos.comprometidoEnPozos(usuario, Moneda.BOB)).isEmpty();
    }
}
