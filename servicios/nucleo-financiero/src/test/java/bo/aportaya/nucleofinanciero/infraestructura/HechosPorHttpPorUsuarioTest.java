package bo.aportaya.nucleofinanciero.infraestructura;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.nucleofinanciero.infraestructura.clientes.HechosPorHttp;
import bo.aportaya.plataforma.dominio.Moneda;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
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
 * Carril Q y condicion 228 · «tiene obligaciones abiertas» y «comprometido en pozos» de la persona de la sesion, en UNA llamada a
 * {@code aportes}, con los ejemplos de {@code contratos/pactos/nucleo-financiero-aportes-mis-compromisos.json}. Tres niveles (regla
 * 65): correcto, limite, invalido; {@code aportes} es un doble declarado, no el proceso real.
 */
class HechosPorHttpPorUsuarioTest {

    private final UUID usuario = UUID.randomUUID();
    private final Map<String, String> cuerpos = new ConcurrentHashMap<>();
    private final Map<String, Integer> estados = new ConcurrentHashMap<>();
    private final List<String> pedidas = new CopyOnWriteArrayList<>();
    private HttpServer server;
    private HechosPorHttp hechos;

    @BeforeEach
    void iniciar() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            String ruta = exchange.getRequestURI().getPath();
            pedidas.add(ruta);
            byte[] raw = cuerpos.getOrDefault(ruta, "{}").getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(estados.getOrDefault(ruta, 200), raw.length);
            try (var salida = exchange.getResponseBody()) {
                salida.write(raw);
            }
        });
        server.start();
        String url = "http://127.0.0.1:" + server.getAddress().getPort();
        hechos = new HechosPorHttp(clienteEstricto(), url, url);
        sesionDe(usuario);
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

    private static void sesionDe(UUID quien) {
        SecurityContextHolder.getContext()
                .setAuthentication(new JwtAuthenticationToken(Jwt.withTokenValue("t")
                        .header("alg", "none")
                        .subject(quien.toString())
                        .build()));
    }

    private static final String RUTA = "/aportes/mis-compromisos";
    private static final String PACTO = "contratos/pactos/nucleo-financiero-aportes-mis-compromisos.json";

    private void responde(String cuerpo) {
        cuerpos.put(RUTA, cuerpo);
    }

    private static String ejemplo(String id) throws IOException {
        Path raiz = Path.of("").toAbsolutePath();
        while (!Files.isRegularFile(raiz.resolve(PACTO))) {
            raiz = raiz.getParent();
        }
        for (JsonNode i : new ObjectMapper()
                .readTree(Files.readString(raiz.resolve(PACTO)))
                .path("interacciones")) {
            if (id.equals(i.path("id").asText())) {
                return i.at("/respuesta/ejemplo").toString();
            }
        }
        throw new IllegalStateException("el pacto no tiene " + id);
    }

    @Test
    @DisplayName(
            "correcto (pacto): lo comprometido es deudaVigente mas porAportar, en una sola llamada y sin decir quien es")
    void conCuotas() throws IOException {
        responde(ejemplo("con-cuotas"));

        assertThat(hechos.comprometidoEnPozos(usuario, Moneda.BOB).orElseThrow().toString())
                .isEqualTo("1500.00");
        assertThat(pedidas).containsExactly(RUTA);
        assertThat(hechos.tieneObligacionesAbiertas(usuario)).isTrue();
    }

    @Test
    @DisplayName("limite (pacto): sin grupos, o con todo pagado, es cero y no debe nada: distinto de no saber")
    void sinNada() throws IOException {
        for (String cuerpo : List.of(
                ejemplo("sin-grupos"),
                "{\"obligacionesAbiertas\":0,\"porMoneda\":[{\"moneda\":\"BOB\",\"deudaVigente\":\"0.00\",\"porAportar\":\"0.00\"}]}")) {
            responde(cuerpo);
            assertThat(hechos.tieneObligacionesAbiertas(usuario)).isFalse();
            assertThat(hechos.comprometidoEnPozos(usuario, Moneda.BOB)
                            .orElseThrow()
                            .esCero())
                    .isTrue();
        }
    }

    @Test
    @DisplayName("limite: plata comprometida en OTRA moneda no se suma ni se convierte: se omite; en cero, no molesta")
    void otraMoneda() {
        String dos =
                """
                {"obligacionesAbiertas":1,"campoNuevoQueNoConozco":true,"porMoneda":[
                  {"moneda":"BOB","deudaVigente":"100.00","porAportar":"0.00"},
                  {"moneda":"USD","deudaVigente":"0.00","porAportar":"%s"}]}""";
        responde(dos.formatted("40.00"));
        assertThat(hechos.comprometidoEnPozos(usuario, Moneda.BOB)).isEmpty();
        assertThat(hechos.tieneObligacionesAbiertas(usuario)).isTrue();

        responde(dos.formatted("0.00"));
        assertThat(hechos.comprometidoEnPozos(usuario, Moneda.BOB).orElseThrow().toString())
                .isEqualTo("100.00");
    }

    @Test
    @DisplayName(
            "invalido: la sesion no es la del titular (un operador, un trabajo) · Entonces no se sabe: se asume que"
                    + " tiene obligaciones, se omite lo comprometido y NO se llama a nadie")
    void sesionAjena() throws IOException {
        responde(ejemplo("sin-grupos"));
        sesionDe(UUID.randomUUID());

        assertThat(hechos.tieneObligacionesAbiertas(usuario)).isTrue();
        assertThat(hechos.comprometidoEnPozos(usuario, Moneda.BOB)).isEmpty();
        SecurityContextHolder.clearContext();
        assertThat(hechos.tieneObligacionesAbiertas(usuario)).isTrue();
        assertThat(pedidas).isEmpty();
    }

    @Test
    @DisplayName(
            "invalido: aportes sin la ruta (version anterior), caido, ilegible, a medias o apagado · Entonces tiene"
                    + " obligaciones (cerrado) y lo comprometido se omite, nunca cero")
    void noSeSabe() throws IOException {
        responde(ejemplo("sin-grupos"));
        for (int codigo : new int[] {403, 404, 500, 503}) {
            estados.put(RUTA, codigo);
            nadaSeSabe("" + codigo);
        }
        estados.clear();
        for (String malo : List.of("esto no es json", "{}", "{\"obligacionesAbiertas\":0}", "{\"porMoneda\":[]}")) {
            responde(malo);
            nadaSeSabe(malo);
        }
        for (String importe : List.of("\"abc\"", "\"1.001\"", "null")) {
            responde(
                    "{\"obligacionesAbiertas\":0,\"porMoneda\":[{\"moneda\":\"BOB\",\"deudaVigente\":%s,\"porAportar\":\"0.00\"}]}"
                            .formatted(importe));
            assertThat(hechos.comprometidoEnPozos(usuario, Moneda.BOB))
                    .as(importe)
                    .isEmpty();
        }
        responde(ejemplo("sin-grupos"));
        server.stop(0);
        nadaSeSabe("apagado");
    }

    private void nadaSeSabe(String caso) {
        assertThat(hechos.tieneObligacionesAbiertas(usuario)).as(caso).isTrue();
        assertThat(hechos.comprometidoEnPozos(usuario, Moneda.BOB)).as(caso).isEmpty();
    }
}
