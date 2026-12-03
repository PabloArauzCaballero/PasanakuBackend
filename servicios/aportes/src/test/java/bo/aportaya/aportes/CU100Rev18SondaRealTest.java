package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * REV-18 (segunda pasada) · la SONDA del backoffice (EJEC-18c) contra el PROCESO REAL de aportes, perfil {@code test}:
 * servidor HTTP de verdad (puerto aleatorio), JWT RS256 firmado con una clave de la revisora y publicada en un JWKS local
 * (doble declarado de identidad), base real (Testcontainers). Verifica lo que el front asume: con simulador, la consulta
 * existente responde 200 aun con el UUID nulo (ruta pegada sin grupo) y solo a ADMIN_PLATAFORMA. Datos sintéticos.
 */
@ActiveProfiles("test")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class CU100Rev18SondaRealTest {

    private static final RSAKey CLAVE;
    private static final HttpServer JWKS;

    static {
        try {
            CLAVE = new RSAKeyGenerator(2048).keyID("rev18").generate();
            JWKS = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            byte[] cuerpo = new JWKSet(CLAVE.toPublicJWK()).toString().getBytes(StandardCharsets.UTF_8);
            JWKS.createContext("/jwks.json", x -> {
                x.getResponseHeaders().add("Content-Type", "application/json");
                x.sendResponseHeaders(200, cuerpo.length);
                x.getResponseBody().write(cuerpo);
                x.close();
            });
            JWKS.start();
        } catch (Exception e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    @AfterAll
    static void bajarJwks() {
        JWKS.stop(0);
    }

    @DynamicPropertySource
    static void configuracion(DynamicPropertyRegistry registro) {
        var contenedor = BaseDePrueba.contenedor();
        registro.add("spring.datasource.url", contenedor::getJdbcUrl);
        registro.add("spring.datasource.username", contenedor::getUsername);
        registro.add("spring.datasource.password", contenedor::getPassword);
        registro.add("spring.kafka.bootstrap-servers", () -> "localhost:9092");
        registro.add(
                "aportaya.jwt.jwks-uri",
                () -> "http://127.0.0.1:" + JWKS.getAddress().getPort() + "/jwks.json");
        registro.add("SEGURIDAD_PIMIENTA", () -> "pimienta-de-prueba");
        registro.add("APORTES_WEBHOOK_SECRETO", () -> "secreto-webhook-solo-para-la-sonda-de-la-revisora");
    }

    @LocalServerPort
    private int puerto;

    private final HttpClient cliente = HttpClient.newHttpClient();

    private static String token(List<String> permisos) throws Exception {
        var reclamos = new JWTClaimsSet.Builder()
                .subject(UUID.randomUUID().toString())
                .claim("rol", "operador")
                .claim("permisos", permisos)
                .issueTime(Date.from(Instant.now()))
                .expirationTime(Date.from(Instant.now().plusSeconds(300)))
                .build();
        var jwt = new SignedJWT(
                new JWSHeader.Builder(JWSAlgorithm.RS256).keyID("rev18").build(), reclamos);
        jwt.sign(new RSASSASigner(CLAVE));
        return jwt.serialize();
    }

    private HttpResponse<String> get(String ruta, String token) throws Exception {
        var pedido = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + puerto + ruta))
                .GET();
        if (token != null) {
            pedido.header("Authorization", "Bearer " + token);
        }
        return cliente.send(pedido.build(), HttpResponse.BodyHandlers.ofString());
    }

    @Test
    @DisplayName("REV-18b correcto · TEST: la sonda con el UUID nulo responde 200 con lista vacia (ADMIN_PLATAFORMA)")
    void sondaConUuidNulo() throws Exception {
        var r = get(
                "/qr/simulador/grupos/00000000-0000-0000-0000-000000000000/pagos", token(List.of("ADMIN_PLATAFORMA")));
        System.out.println("REV18B sonda nulo -> " + r.statusCode() + " " + r.body());
        assertThat(r.statusCode()).isEqualTo(200);
        assertThat(r.body()).contains("\"items\":[]");
    }

    @Test
    @DisplayName("REV-18b limite · TEST: grupo inexistente cualquiera -> 200 vacio (la sonda no distingue grupos)")
    void sondaConGrupoCualquiera() throws Exception {
        var r = get("/qr/simulador/grupos/" + UUID.randomUUID() + "/pagos", token(List.of("ADMIN_PLATAFORMA")));
        System.out.println("REV18B sonda grupo al azar -> " + r.statusCode() + " " + r.body());
        assertThat(r.statusCode()).isEqualTo(200);
    }

    @Test
    @DisplayName("REV-18b invalido · TEST: sin token 401; sin ADMIN_PLATAFORMA 403; ruta inexistente 404")
    void sondaInvalida() throws Exception {
        String ruta = "/qr/simulador/grupos/00000000-0000-0000-0000-000000000000/pagos";
        var sinToken = get(ruta, null);
        var sinPermiso = get(ruta, token(List.of("BILLETERA_VER", "BILLETERA_OPERAR")));
        var inexistente = get("/qr/simulador/no-existe", token(List.of("ADMIN_PLATAFORMA")));
        System.out.println("REV18B sin token -> " + sinToken.statusCode() + " · sin permiso -> "
                + sinPermiso.statusCode() + " · inexistente -> " + inexistente.statusCode());
        assertThat(sinToken.statusCode()).isEqualTo(401);
        assertThat(sinPermiso.statusCode()).isEqualTo(403);
        assertThat(inexistente.statusCode()).isEqualTo(404);
    }
}
