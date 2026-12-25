package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.garantia.infraestructura.TitularDelParticipantePorHttp;
import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import bo.aportaya.plataforma.web.clientes.ConfiguracionDeCircuito;
import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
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
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;
import org.springframework.web.client.RestClient;

/**
 * El proceso REAL de `grupos` para {@link CU25TitularContraGruposRealTest}: su {@code bootJar} corre aparte sobre la misma
 * PostgreSQL de la prueba, con un JWKS local que firma el token de la cuenta de servicio de garantia. Lo unico doble es la
 * identidad (el token no lo emite `identidad`).
 */
final class GruposReal {

    private GruposReal() {}

    static final HttpClient HTTP = HttpClient.newHttpClient();
    static final Base64.Encoder B64 = Base64.getUrlEncoder().withoutPadding();

    static com.sun.net.httpserver.HttpServer jwks;
    static KeyPair clave;
    static int puertoDeGrupos;
    static Process grupos;
    static Path bitacora;

    static void levantar() throws Exception {
        publicarLaClave();
        puertoDeGrupos = puertoLibre();
        arrancarGrupos();
    }

    /** El JWKS local con el que un servicio real verifica los tokens que firma esta prueba. */
    static void publicarLaClave() throws Exception {
        clave = KeyPairGenerator.getInstance("RSA").generateKeyPair();
        var publica = (RSAPublicKey) clave.getPublic();
        String json = "{\"keys\":[{\"kty\":\"RSA\",\"alg\":\"RS256\",\"use\":\"sig\",\"kid\":\"k1\",\"n\":\""
                + B64.encodeToString(sinSigno(publica.getModulus().toByteArray())) + "\",\"e\":\""
                + B64.encodeToString(sinSigno(publica.getPublicExponent().toByteArray())) + "\"}]}";
        jwks = com.sun.net.httpserver.HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        jwks.createContext("/jwks.json", x -> {
            byte[] cuerpo = json.getBytes(StandardCharsets.UTF_8);
            x.getResponseHeaders().add("Content-Type", "application/json");
            x.sendResponseHeaders(200, cuerpo.length);
            x.getResponseBody().write(cuerpo);
            x.close();
        });
        jwks.start();
    }

    static void apagarTodo() throws Exception {
        pararGrupos();
        if (jwks != null) {
            jwks.stop(0);
        }
    }

    // ------------------------------------------------------------------ el proceso real de grupos

    static Path jarDeGrupos() throws IOException {
        String carpeta = System.getProperty("aportaya.pruebas.grupos-jar-dir");
        assertThat(carpeta)
                .as("la propiedad aportaya.pruebas.grupos-jar-dir la fija el build de garantia")
                .isNotNull();
        try (Stream<Path> jars = Files.list(Path.of(carpeta))) {
            List<Path> candidatos = jars.filter(p -> p.getFileName().toString().startsWith("grupos-"))
                    .filter(p -> p.getFileName().toString().endsWith(".jar"))
                    .filter(p -> !p.getFileName().toString().contains("plain"))
                    .toList();
            assertThat(candidatos).as("el bootJar de grupos en %s", carpeta).hasSize(1);
            return candidatos.get(0);
        }
    }

    static void arrancarGrupos() throws Exception {
        var contenedor = BaseDePrueba.contenedor();
        bitacora = Files.createTempFile("grupos-real-", ".log");
        grupos = new ProcessBuilder(
                        Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                        "-jar",
                        jarDeGrupos().toString(),
                        "--server.port=" + puertoDeGrupos,
                        "--spring.datasource.url=" + contenedor.getJdbcUrl(),
                        "--spring.datasource.username=" + contenedor.getUsername(),
                        "--spring.datasource.password=" + contenedor.getPassword(),
                        "--spring.kafka.bootstrap-servers=localhost:9092",
                        "--aportaya.jwt.jwks-uri=http://127.0.0.1:"
                                + jwks.getAddress().getPort() + "/jwks.json",
                        "--SEGURIDAD_PIMIENTA=pimienta-de-prueba")
                .redirectErrorStream(true)
                .redirectOutput(bitacora.toFile())
                .start();
        long limite = System.nanoTime() + Duration.ofSeconds(150).toNanos();
        while (System.nanoTime() < limite) {
            assertThat(grupos.isAlive())
                    .as("grupos murio al arrancar; bitacora en %s", bitacora)
                    .isTrue();
            try {
                // Cualquier respuesta HTTP (aqui un 401: sin token) prueba que el proceso ya sirve.
                if (HTTP.send(get(UUID.randomUUID(), null), HttpResponse.BodyHandlers.discarding())
                                .statusCode()
                        > 0) {
                    return;
                }
            } catch (IOException aunNoEscucha) {
                Thread.sleep(500);
            }
        }
        throw new AssertionError("grupos no respondio a tiempo; bitacora en " + bitacora);
    }

    static boolean vivo() {
        return grupos != null && grupos.isAlive();
    }

    static void pararGrupos() throws Exception {
        if (grupos != null) {
            grupos.destroy();
            if (!grupos.waitFor(15, java.util.concurrent.TimeUnit.SECONDS)) {
                grupos.destroyForcibly().waitFor();
            }
        }
    }

    static int puertoLibre() throws IOException {
        try (var s = new ServerSocket(0, 0, InetAddress.getLoopbackAddress())) {
            return s.getLocalPort();
        }
    }

    // ------------------------------------------------------------------ token y peticiones

    static byte[] sinSigno(byte[] entero) {
        return entero.length > 1 && entero[0] == 0 ? java.util.Arrays.copyOfRange(entero, 1, entero.length) : entero;
    }

    static String token(String rol, String... permisos) throws Exception {
        return token(clave, rol, permisos);
    }

    static String token(KeyPair firmante, String rol, String... permisos) throws Exception {
        String cabecera = B64.encodeToString(
                "{\"alg\":\"RS256\",\"typ\":\"JWT\",\"kid\":\"k1\"}".getBytes(StandardCharsets.UTF_8));
        String lista = String.join(
                ",", java.util.Arrays.stream(permisos).map(p -> "\"" + p + "\"").toList());
        String cuerpo = B64.encodeToString(
                ("{\"iss\":\"aportaya-identidad\",\"aud\":[\"aportaya-grupos\",\"aportaya-aportes\"],\"sub\":\""
                                + UUID.randomUUID()
                                + "\",\"rol\":\"" + rol
                                + "\",\"permisos\":[" + lista + "],\"dispositivo\":\"dispositivo-de-prueba\",\"iat\":"
                                + Instant.now().getEpochSecond() + ",\"exp\":"
                                + Instant.now().plusSeconds(600).getEpochSecond() + "}")
                        .getBytes(StandardCharsets.UTF_8));
        var firma = Signature.getInstance("SHA256withRSA");
        firma.initSign(firmante.getPrivate());
        firma.update((cabecera + "." + cuerpo).getBytes(StandardCharsets.US_ASCII));
        return cabecera + "." + cuerpo + "." + B64.encodeToString(firma.sign());
    }

    static HttpRequest get(UUID participante, String token) {
        var b = HttpRequest.newBuilder(URI.create(
                        "http://127.0.0.1:" + puertoDeGrupos + "/grupos/participantes/" + participante + "/titular"))
                .timeout(Duration.ofSeconds(10));
        if (token != null) {
            b.header("Authorization", "Bearer " + token);
        }
        return b.build();
    }

    static TitularDelParticipantePorHttp adaptador() throws Exception {
        var fabrica = new org.springframework.http.client.SimpleClientHttpRequestFactory();
        fabrica.setConnectTimeout(1000);
        fabrica.setReadTimeout(5000);
        return new TitularDelParticipantePorHttp(
                RestClient.builder().requestFactory(fabrica),
                "http://127.0.0.1:" + puertoDeGrupos,
                ConfiguracionDeCircuito.porOmision(),
                CredencialDeServicio.fija(token("PARTICIPANTE", "SERVICIO_GARANTIA")));
    }
}
