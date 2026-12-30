package bo.aportaya.nucleofinanciero;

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
import org.jooq.DSLContext;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;

/**
 * La {@code tarifas} REAL: su {@code bootJar} corre como un proceso aparte sobre la misma PostgreSQL de la prueba, con el
 * rol {@code svc_tarifas} y verificando firmas de verdad. Como {@code GruposReal} (garantia). Lo unico doble es la
 * identidad: los tokens los firma esta clase, no {@code identidad}. Sin Kafka.
 */
final class TarifasReal {

    private static final Base64.Encoder B64 = Base64.getUrlEncoder().withoutPadding();
    private static final Duration ARRANQUE = Duration.ofSeconds(110);

    private static KeyPair clave;
    private static HttpServer jwks;
    private static Process proceso;
    private static int puerto;

    private TarifasReal() {}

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
        var base = BaseDePrueba.contenedor();
        var bitacora = Files.createTempFile("tarifas-real-", ".log");
        proceso = new ProcessBuilder(
                        Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                        "-jar",
                        jar().toString(),
                        "--server.port=" + puerto,
                        "--spring.datasource.url=" + base.getJdbcUrl(),
                        "--spring.datasource.username=" + base.getUsername(),
                        "--spring.datasource.password=" + base.getPassword(),
                        "--spring.datasource.hikari.connection-init-sql=SET ROLE svc_tarifas",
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
        var pedido = HttpRequest.newBuilder(URI.create(url() + "/comisiones/cotizaciones"))
                .timeout(Duration.ofSeconds(10))
                .POST(HttpRequest.BodyPublishers.noBody())
                .build();
        long limite = System.nanoTime() + ARRANQUE.toNanos();
        try (var http = HttpClient.newHttpClient()) {
            while (System.nanoTime() < limite) {
                assertThat(proceso.isAlive())
                        .as("tarifas murio al arrancar; bitacora en %s", bitacora)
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
        throw new AssertionError("tarifas no respondio a tiempo; bitacora en " + bitacora);
    }

    static void apagar() throws Exception {
        SecurityContextHolder.clearContext();
        if (proceso != null) {
            proceso.destroy();
            if (!proceso.waitFor(15, TimeUnit.SECONDS)) {
                proceso.destroyForcibly().waitFor();
            }
        }
        if (jwks != null) {
            jwks.stop(0);
        }
    }

    private static Path jar() throws IOException {
        String carpeta = System.getProperty("aportaya.pruebas.tarifas-jar-dir");
        assertThat(carpeta).as("la fija el build de este servicio").isNotNull();
        try (var jars = Files.list(Path.of(carpeta))) {
            return jars.filter(p -> p.getFileName().toString().matches("tarifas-.*(?<!plain)\\.jar"))
                    .findFirst()
                    .orElseThrow();
        }
    }

    /** La peticion en curso llega con el token de esa identidad: es el que se reenvia a tarifas. */
    static void enSesion(UUID sujeto, String rol, String... permisos) {
        var jwt = Jwt.withTokenValue(token(sujeto, rol, permisos))
                .header("alg", "RS256")
                .subject(sujeto.toString())
                .build();
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken(jwt, null));
    }

    static String token(UUID sujeto, String rol, String... permisos) {
        String lista = String.join(
                ",", Arrays.stream(permisos).map(p -> "\"" + p + "\"").toList());
        String firmado = b64("{\"alg\":\"RS256\",\"typ\":\"JWT\",\"kid\":\"k1\"}") + "."
                + b64("{\"iss\":\"aportaya-identidad\",\"aud\":[\"aportaya-tarifas\"],\"sub\":\"" + sujeto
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

    /** Un tarifario SINTETICO vigente que cobra {@code tasa} (0.05 = 5 %) por ese hecho. Devuelve su codigo. */
    static String tarifario(DSLContext dsl, String hecho, String tasa) {
        String sufijo = UUID.randomUUID().toString().substring(0, 8);
        UUID tarifario = UUID.randomUUID();
        // Nace vigente, como el de la semilla: ponerlo en vigencia despues pide dos personas (R-TAR-30). La base solo
        // se lo
        // deja a la siembra (R-TAR-08), que se declara y vale hasta el final de la transaccion.
        dsl.transaction(c -> {
            DSLContext t = c.dsl();
            t.execute("SELECT set_config('aportaya.semilla', 'si', true)");
            t.execute(
                    """
                    INSERT INTO catalogo.tarifario
                        (id, codigo, version, nombre, estado, moneda_base, vigente_desde, dias_preaviso, publicado_en,
                         url_publicacion, hash_documento)
                    VALUES (?, ?, 1, 'Sintetico', 'VIGENTE', 'BOB', now() - interval '1 day', 30,
                            now() - interval '1 day', 'https://aportaya.test/tarifario', repeat('a', 64))
                    """,
                    tarifario,
                    "REAL-" + sufijo);
            t.execute(
                    """
                    INSERT INTO tarifas.catalogo_hecho_generador
                        (id, codigo, descripcion, entidad_evento, campo_monto_base, unidad_conteo, modulo_origen, activo)
                    SELECT gen_random_uuid(), ?, 'Sintetico', 'transaccion', 'monto', 'OPERACION', '11', true
                     WHERE NOT EXISTS (SELECT 1 FROM tarifas.catalogo_hecho_generador WHERE codigo = ?)
                    """,
                    hecho,
                    hecho);
            t.execute(
                    """
                    INSERT INTO tarifas.politica_redondeo (id, codigo, moneda, unidad_minima, modo, aplica_a)
                    VALUES (gen_random_uuid(), ?, 'BOB', 0.01, 'BANCARIO', 'COMISION')
                    """,
                    "REAL-" + sufijo);
            t.execute(
                    """
                    INSERT INTO nucleo_financiero.cuenta_contable
                        (id, codigo, nombre, tipo, naturaleza, nivel, es_cuenta_de_movimiento, saldo)
                    VALUES (gen_random_uuid(), ?, 'Ingreso sintetico', 'INGRESO', 'ACREEDORA', 4, true, 0)
                    """,
                    "4R" + sufijo);
            t.execute(
                    """
                    INSERT INTO tarifas.concepto_tarifa
                        (id, tarifario_id, hecho_generador_id, politica_redondeo_id, cuenta_ingreso_id, codigo,
                         nombre_comercial, descripcion_usuario, metodo_calculo, base_calculo, valor_porcentual,
                         sujeto_obligado, forma_cobro, momento_cobro, gravado_iva, gravado_it, precio_incluye_impuesto,
                         orden_aplicacion, activo)
                    VALUES (gen_random_uuid(), ?, (SELECT id FROM tarifas.catalogo_hecho_generador WHERE codigo = ?),
                            (SELECT id FROM tarifas.politica_redondeo WHERE codigo = ?),
                            (SELECT id FROM nucleo_financiero.cuenta_contable WHERE codigo = ?), 'COM-REAL',
                            'Comision sintetica', 'Comision sintetica', 'PORCENTUAL', 'MONTO_BOLSA_BRUTO', ?::numeric,
                            'BENEFICIARIO_DEL_TURNO', 'DEDUCCION_DE_ENTREGA', 'AL_LIQUIDAR_ENTREGA', false, false, false,
                            1, true)
                    """,
                    tarifario,
                    hecho,
                    "REAL-" + sufijo,
                    "4R" + sufijo,
                    tasa);
        });
        return "REAL-" + sufijo;
    }

    static int cotizacionesDe(DSLContext dsl, UUID referencia) {
        return dsl.fetchOne("SELECT count(*)::int FROM tarifas.cotizacion_comision WHERE referencia_id = ?", referencia)
                .get(0, Integer.class);
    }
}
