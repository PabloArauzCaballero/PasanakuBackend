package bo.aportaya.entregas.infraestructura;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.ServicioNoDisponible;
import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import com.sun.net.httpserver.HttpServer;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.client.RestClient;

/**
 * Carril I (quinta vuelta) · CU-18, el adaptador {@link TitularPorHttp} contra una identidad DE ENSAYO con la forma publicada
 * ({@code POST /usuarios/{id}/titularidad/verificacion} que contesta {@code {coincide}}), HTTP real del JDK.
 *
 * <p>Lo que fija: QUIEN firma la pregunta (la credencial de SERVICIO, no el token del participante, que no tiene
 * {@code DATOS_SENSIBLES_LEER} y por eso su 403 se leia como «no coincide»), que el veredicto sale de lo que identidad
 * CONTESTO, y que todo lo demas (sin credencial, 401, 403, 500, cuerpo ilegible, kyc caido) es «no se sabe», nunca «no coincide». La
 * integracion contra identidad de verdad vive en {@code despliegue/ensayos/integracion}.
 */
class TitularPorHttpTest {

    private static final UUID PARTICIPANTE = UUID.fromString("f1800000-0000-4000-8000-000000000001");
    private static final String TOKEN_DEL_PARTICIPANTE = "token-del-participante";
    private static final String TOKEN_DE_SERVICIO = "token-de-servicio-entregas";

    private record Pedido(String metodo, String ruta, String autorizacion, String operador, String cuerpo) {}

    private final SimpleMeterRegistry metricas = new SimpleMeterRegistry();
    private HttpServer identidad;
    private final List<Pedido> recibidos = new CopyOnWriteArrayList<>();
    private volatile int estado = 200;
    private volatile String respuesta = "{\"coincide\":true}";
    private boolean detenida;

    @BeforeEach
    void levantar() throws IOException {
        identidad = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        identidad.createContext("/", intercambio -> {
            recibidos.add(new Pedido(
                    intercambio.getRequestMethod(),
                    intercambio.getRequestURI().getPath(),
                    intercambio.getRequestHeaders().getFirst("Authorization"),
                    intercambio.getRequestHeaders().getFirst("Token-Del-Operador"),
                    new String(intercambio.getRequestBody().readAllBytes(), StandardCharsets.UTF_8)));
            byte[] bytes = respuesta.getBytes(StandardCharsets.UTF_8);
            intercambio.getResponseHeaders().add("Content-Type", "application/json");
            intercambio.sendResponseHeaders(estado, bytes.length);
            intercambio.getResponseBody().write(bytes);
            intercambio.close();
        });
        identidad.start();
        sesionDelParticipante();
    }

    @AfterEach
    void apagar() {
        SecurityContextHolder.clearContext();
        detener();
    }

    private void detener() {
        if (!detenida) {
            detenida = true;
            identidad.stop(0);
        }
    }

    private static void sesionDelParticipante() {
        Jwt jwt = Jwt.withTokenValue(TOKEN_DEL_PARTICIPANTE)
                .header("alg", "none")
                .subject(PARTICIPANTE.toString())
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(600))
                .build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
    }

    private TitularPorHttp adaptador(CredencialDeServicio credencial) {
        var fabrica = new SimpleClientHttpRequestFactory();
        fabrica.setConnectTimeout(500);
        fabrica.setReadTimeout(500);
        return new TitularPorHttp(
                RestClient.builder().requestFactory(fabrica),
                "http://127.0.0.1:" + identidad.getAddress().getPort(),
                credencial,
                metricas);
    }

    @Test
    @DisplayName(
            "correcto: la pregunta va firmada con la credencial de SERVICIO (no con el token del participante) y el"
                    + " veredicto es lo que identidad contesto")
    void firmaConLaCredencialDeServicio() {
        var adaptador = adaptador(CredencialDeServicio.fija(TOKEN_DE_SERVICIO));

        assertThat(adaptador.esElMismo(PARTICIPANTE, "Ana Quispe", "1234567")).isTrue();

        assertThat(recibidos).hasSize(1);
        var p = recibidos.get(0);
        assertThat(p.metodo()).isEqualTo("POST");
        assertThat(p.ruta()).isEqualTo("/usuarios/" + PARTICIPANTE + "/titularidad/verificacion");
        assertThat(p.autorizacion()).isEqualTo("Bearer " + TOKEN_DE_SERVICIO);
        assertThat(p.autorizacion()).doesNotContain(TOKEN_DEL_PARTICIPANTE);
        // AMB-F15: el token de la persona viaja aparte, para que identidad deje el rastro como lectura propia.
        assertThat(p.operador()).isEqualTo(TOKEN_DEL_PARTICIPANTE);
        assertThat(p.cuerpo()).contains("\"nombreCompleto\":\"Ana Quispe\"").contains("\"documento\":\"1234567\"");

        respuesta = "{\"coincide\":false}";
        assertThat(adaptador.esElMismo(PARTICIPANTE, "Otra Persona", "1234567")).isFalse();
    }

    @Test
    @DisplayName("rechaza (AMB-F15): sin la sesion de la persona no sale ninguna peticion y no se dice «no coincide»")
    void sinLaPersonaNoPregunta() {
        SecurityContextHolder.clearContext();

        noSeSabe(adaptador(CredencialDeServicio.fija(TOKEN_DE_SERVICIO)), "sin_sesion");
        assertThat(recibidos).isEmpty();
    }

    @Test
    @DisplayName("rechaza: sin credencial de servicio no sale ninguna peticion y no se dice «no coincide»")
    void sinCredencialNoPregunta() {
        noSeSabe(adaptador(CredencialDeServicio.ninguna()), "sin_credencial");
        assertThat(recibidos).isEmpty();
    }

    @ParameterizedTest(name = "rechaza: kyc contesta {0}: no se sabe, y queda contada la causa")
    @ValueSource(ints = {401, 403, 422, 429, 500, 503})
    void kycNoDaUnVeredicto(int codigo) {
        estado = codigo;
        respuesta = "{\"codigo\":\"AP-SEG-01\"}";

        noSeSabe(adaptador(CredencialDeServicio.fija(TOKEN_DE_SERVICIO)), "http_" + codigo);
    }

    @Test
    @DisplayName("rechaza: un cuerpo sin veredicto o ilegible, o kyc apagado: no se sabe")
    void ilegibleOCaido() {
        var adaptador = adaptador(CredencialDeServicio.fija(TOKEN_DE_SERVICIO));

        respuesta = "{}";
        noSeSabe(adaptador, "ilegible");
        respuesta = "esto no es json";
        noSeSabe(adaptador, "sin_respuesta");
        detener();
        noSeSabe(adaptador, "sin_respuesta");
    }

    /** No es un «no»: sale 503 con su codigo, sin nada de lo que la persona escribio, y sube el contador de esa causa. */
    private void noSeSabe(TitularPorHttp adaptador, String causa) {
        double antes = contadas(causa);
        assertThatThrownBy(() -> adaptador.esElMismo(PARTICIPANTE, "Ana Quispe", "1234567"))
                .isInstanceOfSatisfying(ServicioNoDisponible.class, e -> {
                    assertThat(e.codigo().valor()).isEqualTo("AP-CU18-19");
                    assertThat(e.getMessage()).doesNotContain("coincide", "Ana Quispe", "1234567");
                });
        assertThat(contadas(causa)).isEqualTo(antes + 1);
    }

    private double contadas(String causa) {
        return metricas.counter(TitularPorHttp.SIN_COMPROBAR, "causa", causa).count();
    }
}
