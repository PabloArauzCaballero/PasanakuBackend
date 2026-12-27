package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.security.interfaces.RSAPublicKey;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.Base64;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * El proceso REAL de {@code grupos}: su {@code bootJar} corre aparte sobre la misma PostgreSQL de la prueba, con el rol
 * {@code svc_grupos} y verificando firmas de verdad. Como {@link TarifasReal}, y se puede apagar y volver a prender. Lo
 * unico doble es la identidad: los tokens los firma esta clase. Sin Kafka.
 */
final class GruposReal {

    private static final Base64.Encoder B64 = Base64.getUrlEncoder().withoutPadding();
    private static final Duration ARRANQUE = Duration.ofSeconds(110);

    private static KeyPair clave;
    private static HttpServer jwks;
    private static Process proceso;
    private static int puerto;

    private GruposReal() {}

    static String url() {
        return "http://127.0.0.1:" + puerto;
    }

    static void levantar() throws Exception {
        clave = KeyPairGenerator.getInstance("RSA").generateKeyPair();
        var publica = (RSAPublicKey) clave.getPublic();
        byte[] json = ("{\"keys\":[{\"kty\":\"RSA\",\"alg\":\"RS256\",\"use\":\"sig\",\"kid\":\"k1\",\"n\":\""
                        + B64.encodeToString(sinSigno(publica.getModulus().toByteArray())) + "\",\"e\":\""
                        + B64.encodeToString(
                                sinSigno(publica.getPublicExponent().toByteArray())) + "\"}]}")
                .getBytes(StandardCharsets.UTF_8);
        jwks = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        jwks.createContext("/jwks.json", x -> {
            x.getResponseHeaders().add("Content-Type", "application/json");
            x.sendResponseHeaders(200, json.length);
            x.getResponseBody().write(json);
            x.close();
        });
        jwks.start();
        try (var libre = new ServerSocket(0, 0, InetAddress.getLoopbackAddress())) {
            puerto = libre.getLocalPort();
        }
        prender();
    }

    static void prender() throws Exception {
        var base = BaseDePrueba.contenedor();
        var bitacora = Files.createTempFile("grupos-real-", ".log");
        proceso = new ProcessBuilder(
                        Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                        "-jar",
                        jar().toString(),
                        "--server.port=" + puerto,
                        "--spring.datasource.url=" + base.getJdbcUrl(),
                        "--spring.datasource.username=" + base.getUsername(),
                        "--spring.datasource.password=" + base.getPassword(),
                        "--spring.datasource.hikari.connection-init-sql=SET ROLE svc_grupos",
                        "--spring.kafka.bootstrap-servers=localhost:9092",
                        "--aportaya.jwt.jwks-uri=http://127.0.0.1:"
                                + jwks.getAddress().getPort() + "/jwks.json",
                        "--SEGURIDAD_PIMIENTA=pimienta-de-prueba")
                .redirectErrorStream(true)
                .redirectOutput(bitacora.toFile())
                .start();
        esperarQueConteste(bitacora);
    }

    private static void esperarQueConteste(Path bitacora) throws Exception {
        var pedido = HttpRequest.newBuilder(URI.create(url() + "/grupos/participantes/" + new UUID(0, 0) + "/titular"))
                .timeout(Duration.ofSeconds(10))
                .GET()
                .build();
        long limite = System.nanoTime() + ARRANQUE.toNanos();
        try (var http = HttpClient.newHttpClient()) {
            while (System.nanoTime() < limite) {
                assertThat(proceso.isAlive())
                        .as("grupos murio al arrancar; bitacora en %s", bitacora)
                        .isTrue();
                try {
                    // Un 401 (sin token) ya prueba que el proceso sirve.
                    assertThat(http.send(pedido, HttpResponse.BodyHandlers.discarding())
                                    .statusCode())
                            .isEqualTo(401);
                    return;
                } catch (IOException todaviaNoEscucha) {
                    TimeUnit.MILLISECONDS.sleep(300);
                }
            }
        }
        throw new AssertionError("grupos no respondio a tiempo; bitacora en " + bitacora);
    }

    /** Se cae el servicio; la identidad sigue. */
    static void caer() throws Exception {
        if (proceso != null) {
            proceso.destroy();
            if (!proceso.waitFor(15, TimeUnit.SECONDS)) {
                proceso.destroyForcibly().waitFor();
            }
        }
    }

    static void apagar() throws Exception {
        caer();
        if (jwks != null) {
            jwks.stop(0);
        }
    }

    private static Path jar() throws IOException {
        String carpeta = System.getProperty("aportaya.pruebas.grupos-jar-dir");
        assertThat(carpeta).as("la fija el build de este servicio").isNotNull();
        try (var jars = Files.list(Path.of(carpeta))) {
            return jars.filter(p -> p.getFileName().toString().matches("grupos-.*(?<!plain)\\.jar"))
                    .findFirst()
                    .orElseThrow();
        }
    }

    static String token(UUID sujeto, String rol, String... permisos) {
        String lista = String.join(
                ",", Arrays.stream(permisos).map(p -> "\"" + p + "\"").toList());
        String firmado = b64("{\"alg\":\"RS256\",\"typ\":\"JWT\",\"kid\":\"k1\"}") + "."
                + b64("{\"iss\":\"aportaya-identidad\",\"aud\":[\"aportaya-grupos\"],\"sub\":\"" + sujeto
                        + "\",\"rol\":\"" + rol
                        + "\",\"permisos\":[" + lista + "],\"dispositivo\":\"dispositivo-de-prueba\",\"iat\":"
                        + Instant.now().getEpochSecond() + ",\"exp\":"
                        + Instant.now().plusSeconds(600).getEpochSecond() + "}");
        try {
            var firma = Signature.getInstance("SHA256withRSA");
            firma.initSign(clave.getPrivate());
            firma.update(firmado.getBytes(StandardCharsets.US_ASCII));
            return firmado + "." + B64.encodeToString(firma.sign());
        } catch (java.security.GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String b64(String texto) {
        return B64.encodeToString(texto.getBytes(StandardCharsets.UTF_8));
    }

    private static byte[] sinSigno(byte[] entero) {
        return entero[0] == 0 ? Arrays.copyOfRange(entero, 1, entero.length) : entero;
    }
}
