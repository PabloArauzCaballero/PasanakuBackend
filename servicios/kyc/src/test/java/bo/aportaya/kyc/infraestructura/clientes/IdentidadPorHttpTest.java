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
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.client.RestClient;

/**
 * H4.S3.M4 (AMB-F10) · el cliente de kyc hacia identidad contra un servidor HTTP de verdad (local, en memoria del
 * proceso), que hace de DOBLE de identidad con su contrato: {@code POST /usuarios/titulares/consulta} y
 * {@code POST /usuarios/verificaciones/correo/{id}/comprobacion}. Se ejercita el transporte real: cabeceras, cuerpo,
 * lotes de 200, tiempo maximo y circuito.
 *
 * <p>Tres niveles: correcto (titulares, firma con la credencial de SERVICIO, traza propagada; 204 de la comprobacion);
 * limite (mas de 200 identificadores van en dos pedidos; un titular desconocido no aparece; lista vacia no llama);
 * invalido (5xx, timeout, red caida, sin credencial: AP-CU01-13 y nunca un 500; 422 de la comprobacion: AP-CU01-09).
 */
class IdentidadPorHttpTest {

    private static final ObjectMapper JSON = new ObjectMapper();

    private HttpServer servidor;
    private final List<JsonNode> cuerpos = new ArrayList<>();
    private final List<String> autorizaciones = new ArrayList<>();
    private final List<String> trazas = new ArrayList<>();
    private final List<String> operadores = new ArrayList<>();

    /** El token de acceso (sintetico) del operador que esta en la peticion de kyc: lo pone el filtro de seguridad. */
    private static final String TOKEN_DEL_OPERADOR = "token-de-acceso-del-operador-sintetico";

    private volatile int estado = 200;
    private volatile long demora;

    @BeforeEach
    void levantar() throws IOException {
        servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        servidor.createContext("/usuarios/titulares/consulta", this::titulares);
        servidor.createContext("/usuarios/verificaciones/correo/", this::comprobacion);
        servidor.start();
        operadorEnSesion();
    }

    @AfterEach
    void bajar() {
        servidor.stop(0);
        SecurityContextHolder.clearContext();
    }

    private static void operadorEnSesion() {
        Jwt jwt = Jwt.withTokenValue(TOKEN_DEL_OPERADOR)
                .header("alg", "RS256")
                .subject(UUID.randomUUID().toString())
                .claim("rol", "BACKOFFICE")
                .build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
    }

    private void anotar(HttpExchange intercambio) throws IOException {
        cuerpos.add(JSON.readTree(intercambio.getRequestBody().readAllBytes()));
        autorizaciones.add(intercambio.getRequestHeaders().getFirst("Authorization"));
        trazas.add(intercambio.getRequestHeaders().getFirst("X-Request-Id"));
        operadores.add(intercambio.getRequestHeaders().getFirst("Token-Del-Operador"));
        if (demora > 0) {
            try {
                Thread.sleep(demora);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }

    /** Devuelve un titular sintetico por cada id pedido salvo el ultimo: un id que identidad no conoce. */
    private void titulares(HttpExchange intercambio) throws IOException {
        anotar(intercambio);
        if (estado != 200) {
            intercambio.sendResponseHeaders(estado, -1);
            intercambio.close();
            return;
        }
        var ids = cuerpos.get(cuerpos.size() - 1).get("usuarioIds");
        var salida = JSON.createArrayNode();
        for (int i = 0; i < ids.size() - 1; i++) {
            salida.addObject()
                    .put("usuarioId", ids.get(i).asText())
                    .put("nombres", "Nombre" + i)
                    .put("apellidos", "Sintetico")
                    .put("telefono", "+59170000000")
                    .putNull("correo");
        }
        byte[] bytes = JSON.writeValueAsBytes(salida);
        intercambio.getResponseHeaders().add("Content-Type", "application/json");
        intercambio.sendResponseHeaders(200, bytes.length);
        intercambio.getResponseBody().write(bytes);
        intercambio.close();
    }

    private void comprobacion(HttpExchange intercambio) throws IOException {
        anotar(intercambio);
        intercambio.sendResponseHeaders(estado == 200 ? 204 : estado, -1);
        intercambio.close();
    }

    private IdentidadPorHttp cliente(CredencialDeServicio credencial, Duration tiempoMaximo) {
        return new IdentidadPorHttp(
                RestClient.builder(),
                "http://127.0.0.1:" + servidor.getAddress().getPort(),
                tiempoMaximo,
                ConfiguracionDeCircuito.porOmision(),
                credencial);
    }

    private IdentidadPorHttp cliente() {
        return cliente(CredencialDeServicio.fija("token-de-servicio-sintetico"), Duration.ofSeconds(2));
    }

    private static void esNoDisponible(ThrowingCallable llamada) {
        assertThatThrownBy(llamada).isInstanceOfSatisfying(ErrorDeNegocio.class, e -> assertThat(
                        e.codigo().valor())
                .isEqualTo("AP-CU01-13"));
    }

    @Test
    @DisplayName("correcto: titulares por lote con la credencial de SERVICIO y la traza; el desconocido no aparece")
    void titularesPorLote() {
        UUID uno = UUID.randomUUID();
        UUID desconocido = UUID.randomUUID();

        var titulares = cliente().de(List.of(uno, desconocido));

        assertThat(titulares).containsOnlyKeys(uno);
        assertThat(titulares.get(uno).nombreCompleto()).isEqualTo("Nombre0 Sintetico");
        assertThat(autorizaciones).containsExactly("Bearer token-de-servicio-sintetico");
        assertThat(operadores).as("P-F6-2: el rastro va a nombre del operador").containsExactly(TOKEN_DEL_OPERADOR);
        assertThat(trazas.get(0)).isNotBlank();
        assertThat(cuerpos.get(0).get("usuarioIds")).hasSize(2);
    }

    @Test
    @DisplayName("correcto (AMB-F15): con un token reenviado (la persona del cotejo) viaja ESE en Token-Del-Operador y"
            + " no el de la peticion; en blanco, el de la peticion")
    void tokenReenviado() {
        UUID uno = UUID.randomUUID();

        cliente().aNombreDe(List.of(uno, UUID.randomUUID()), "token-de-la-persona-sintetico");
        cliente().aNombreDe(List.of(uno, UUID.randomUUID()), " ");

        assertThat(operadores).containsExactly("token-de-la-persona-sintetico", TOKEN_DEL_OPERADOR);
        assertThat(autorizaciones).containsOnly("Bearer token-de-servicio-sintetico");
    }

    @Test
    @DisplayName("limite: 201 identificadores van en dos pedidos (200 + 1); una lista vacia no llama")
    void loteDeDoscientos() {
        var ids = IntStream.range(0, 201).mapToObj(i -> UUID.randomUUID()).toList();

        cliente().de(ids);
        cliente().de(List.of());

        assertThat(cuerpos).hasSize(2);
        assertThat(cuerpos.get(0).get("usuarioIds")).hasSize(200);
        assertThat(cuerpos.get(1).get("usuarioIds")).hasSize(1);
    }

    @Test
    @DisplayName("invalido: 5xx, timeout, red caida o sin credencial son AP-CU01-13, nunca un 500")
    void identidadNoDisponible() {
        estado = 503;
        esNoDisponible(() -> cliente().de(List.of(UUID.randomUUID())));

        estado = 200;
        demora = 600;
        esNoDisponible(() ->
                cliente(CredencialDeServicio.fija("t"), Duration.ofMillis(200)).de(List.of(UUID.randomUUID())));
        demora = 0;

        int pedidosAntes = cuerpos.size();
        esNoDisponible(() ->
                cliente(CredencialDeServicio.ninguna(), Duration.ofSeconds(2)).de(List.of(UUID.randomUUID())));
        assertThat(cuerpos).as("sin credencial no sale ninguna peticion").hasSize(pedidosAntes);

        servidor.stop(0);
        esNoDisponible(() -> cliente().de(List.of(UUID.randomUUID())));
    }

    @Test
    @DisplayName("invalido (P-F6-2): sin operador en la peticion (ninguna sesion con un JWT) no sale ninguna peticion y"
            + " es AP-CU01-13; identidad que responde 400 o 403 por el operador tambien es AP-CU01-13")
    void sinOperadorNoSePregunta() {
        SecurityContextHolder.clearContext();
        esNoDisponible(() -> cliente().de(List.of(UUID.randomUUID())));
        assertThat(cuerpos).as("sin operador no sale ninguna peticion").isEmpty();

        operadorEnSesion();
        for (int rechazo : new int[] {400, 403}) {
            estado = rechazo;
            esNoDisponible(() -> cliente().de(List.of(UUID.randomUUID())));
        }
        assertThat(operadores).containsOnly(TOKEN_DEL_OPERADOR);
    }

    @Test
    @DisplayName("comprobacion: 204 pasa; 422 es AP-CU01-09; 500 es AP-CU01-13; el correo viaja en el cuerpo")
    void comprobacionDeCorreo() {
        UUID verificacion = UUID.randomUUID();
        cliente().comprobar(verificacion, "persona@example.test");
        assertThat(cuerpos.get(0).get("correo").asText()).isEqualTo("persona@example.test");

        estado = 422;
        assertThatThrownBy(() -> cliente().comprobar(verificacion, "otra@example.test"))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU01-09"));

        estado = 500;
        esNoDisponible(() -> cliente().comprobar(verificacion, "persona@example.test"));
        assertThat(new String(autorizaciones.get(0).getBytes(StandardCharsets.UTF_8), StandardCharsets.UTF_8))
                .isEqualTo("Bearer token-de-servicio-sintetico");
    }
}
