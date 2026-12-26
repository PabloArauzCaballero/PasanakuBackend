package bo.aportaya.publicidad.infraestructura;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.web.clientes.ConfiguracionDeCircuito;
import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import bo.aportaya.publicidad.dominio.BilleteraDeCompras.Apartado;
import bo.aportaya.publicidad.dominio.BilleteraDeCompras.Respuesta;
import bo.aportaya.publicidad.socios.dominio.CuentaDelNegocio.Cuenta;
import bo.aportaya.publicidad.socios.infraestructura.CuentaDelNegocioPorHttp;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.client.RestClient;

/**
 * La mitad CONSUMIDORA de {@code contratos/pactos/publicidad-nucleo-financiero.json}: los adaptadores reales mandan
 * exactamente lo pactado (metodo, ruta, quien firma, clave y cuerpo) y concluyen de cada respuesta lo que dice el pacto.
 * El productor lo prueba nucleo-financiero desde el mismo archivo.
 */
class BilleteraPorHttpPactoContratoTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String PERSONA = "token-de-la-persona-del-pacto";
    private static final CredencialDeServicio SERVICIO = CredencialDeServicio.fija("credencial-de-publicidad");
    private static final Pattern MARCADOR = Pattern.compile("\\{(\\w+)}");

    private HttpServer servidor;
    private JsonNode respuesta;
    private String metodo;
    private String ruta;
    private String autorizacion;
    private String clave;
    private JsonNode cuerpo;

    /** Cada marcador, siempre con el mismo valor: los identificadores salen de su nombre. */
    private static String resolver(String texto) {
        return MARCADOR.matcher(texto).replaceAll(m -> valor(m.group(1)));
    }

    private static String valor(String marcador) {
        if ("vence".equals(marcador)) {
            return "2030-01-01T00:00:00Z";
        }
        return marcador.startsWith("evidencia")
                ? marcador + "-sintetica"
                : id(marcador).toString();
    }

    private static UUID id(String marcador) {
        return UUID.nameUUIDFromBytes(marcador.getBytes(StandardCharsets.UTF_8));
    }

    static Stream<JsonNode> interacciones() throws IOException {
        return Stream.concat(
                de("contratos/pactos/publicidad-nucleo-financiero.json"),
                de("contratos/pactos/publicidad-nucleo-financiero-retencion-de-compra.json"));
    }

    private static Stream<JsonNode> de(String archivo) throws IOException {
        Path p = Path.of("").toAbsolutePath();
        while (p != null && !Files.isRegularFile(p.resolve(archivo))) {
            p = p.getParent();
        }
        assertThat(p).as("el pacto existe").isNotNull();
        var pacto = JSON.readTree(Files.readString(p.resolve(archivo), StandardCharsets.UTF_8));
        return StreamSupport.stream(pacto.path("interacciones").spliterator(), false);
    }

    @BeforeEach
    void levantar() throws IOException {
        servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        servidor.createContext("/", this::atender);
        servidor.start();
        var token = Jwt.withTokenValue(PERSONA)
                .header("alg", "none")
                .subject("persona-del-pacto")
                .build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(token));
    }

    @AfterEach
    void bajar() {
        servidor.stop(0);
        SecurityContextHolder.clearContext();
    }

    private void atender(HttpExchange e) throws IOException {
        byte[] recibido = e.getRequestBody().readAllBytes();
        cuerpo = recibido.length == 0 ? null : JSON.readTree(recibido);
        metodo = e.getRequestMethod();
        ruta = e.getRequestURI().getPath();
        autorizacion = e.getRequestHeaders().getFirst("Authorization");
        clave = e.getRequestHeaders().getFirst("Idempotency-Key");
        byte[] salida = respuesta.has("ejemplo")
                ? resolver(respuesta.path("ejemplo").toString()).getBytes(StandardCharsets.UTF_8)
                : new byte[0];
        e.getResponseHeaders().add("Content-Type", "application/json");
        e.sendResponseHeaders(respuesta.path("estado").asInt(), salida.length == 0 ? -1 : salida.length);
        if (salida.length > 0) {
            e.getResponseBody().write(salida);
        }
        e.close();
    }

    @ParameterizedTest(name = "pacto con nucleo-financiero · {0}")
    @MethodSource("interacciones")
    void elClienteCumpleElPacto(JsonNode interaccion) throws IOException {
        respuesta = interaccion.path("respuesta");
        JsonNode pedido = JSON.readTree(resolver(interaccion.path("peticion").toString()));

        String concluye = llamar(interaccion, pedido);

        String nombre = interaccion.path("id").asText();
        assertThat(metodo).as(nombre).isEqualTo(pedido.path("metodo").asText());
        assertThat(ruta).as(nombre).isEqualTo(pedido.path("ruta").asText());
        assertThat(clave).as(nombre).isEqualTo(pedido.path("clave").asText(null));
        assertThat(cuerpo).as(nombre).isEqualTo(pedido.get("cuerpo"));
        assertThat(autorizacion)
                .as(nombre)
                .isEqualTo("Bearer "
                        + ("PERSONA".equals(pedido.path("identidad").asText())
                                ? PERSONA
                                : SERVICIO.vigente().orElseThrow()));
        assertThat(concluye).as(nombre).isEqualTo(interaccion.path("resultado").asText());
    }

    private String llamar(JsonNode interaccion, JsonNode pedido) {
        var fabrica = new SimpleClientHttpRequestFactory();
        fabrica.setConnectTimeout(500);
        fabrica.setReadTimeout(2000);
        var constructor = RestClient.builder().requestFactory(fabrica);
        String url = "http://127.0.0.1:" + servidor.getAddress().getPort();
        var circuito = new ConfiguracionDeCircuito(10, 50, Duration.ofSeconds(30), 1);
        String destino = pedido.path("ruta").asText().split("/")[2];
        if ("cuentaDelNegocio".equals(interaccion.path("puerto").asText())) {
            Cuenta c =
                    new CuentaDelNegocioPorHttp(constructor, url, circuito, SERVICIO).deSocio(UUID.fromString(destino));
            return c.equals(Cuenta.sinCuenta()) ? "SIN_CUENTA" : c.equals(leida()) ? "LEIDA" : c.toString();
        }
        var billetera = new BilleteraPorHttp(
                constructor, url, circuito, SERVICIO, compra -> Optional.of(id("socio")), new SimpleMeterRegistry());
        String conClave = pedido.path("clave").asText();
        if ("consultar".equals(interaccion.path("puerto").asText())) {
            var c = billetera.consultar(retencion(pedido));
            assertThat(c.retencionId().isPresent())
                    .isEqualTo(respuesta.path("ejemplo").path("retencion").isObject());
            return c.hallazgo().name();
        }
        Respuesta r =
                switch (interaccion.path("puerto").asText()) {
                    case "retener" -> billetera.retener(apartado(pedido.path("cuerpo")), conClave);
                    case "marcarEjecucionPendiente" -> billetera.marcarEjecucionPendiente(retencion(pedido), conClave);
                    case "pagar" -> billetera.pagar(retencion(pedido), conClave);
                    case "liberar" -> billetera.liberar(retencion(pedido), conClave);
                    default -> throw new IllegalStateException("puerto sin adaptador en el pacto");
                };
        for (var campo : new String[] {"transaccionId", "retencionId"}) {
            if (respuesta.path("campos").toString().contains(campo)) {
                assertThat(r.referenciaId())
                        .contains(UUID.fromString(
                                resolver(respuesta.path("ejemplo").path(campo).asText())));
            }
        }
        return r.resultado().name();
    }

    private Cuenta leida() {
        var ejemplo = respuesta.path("ejemplo");
        return Cuenta.leida(
                ejemplo.path("enmascarado").asText(),
                ejemplo.path("estadoVerificacion").asText());
    }

    private static UUID retencion(JsonNode pedido) {
        return UUID.fromString(pedido.path("ruta").asText().split("/")[3]);
    }

    private static Apartado apartado(JsonNode cuerpo) {
        var confirmacion = cuerpo.path("confirmacionDeCompra");
        return new Apartado(
                UUID.fromString(cuerpo.path("referenciaId").asText()),
                UUID.fromString(cuerpo.path("cuentaBilleteraId").asText()),
                new BigDecimal(cuerpo.at("/monto/monto").asText()),
                cuerpo.at("/monto/moneda").asText(),
                OffsetDateTime.parse(cuerpo.path("expiraEn").asText()),
                id("publicacion"),
                confirmacion.path("claveDeCompra").asText("sin-confirmar"),
                Optional.ofNullable(confirmacion.path("evidenciaMfa").asText(null)));
    }
}
