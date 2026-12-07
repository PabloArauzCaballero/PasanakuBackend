package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.garantia.aplicacion.AperturaAutomaticaDelExpediente;
import bo.aportaya.garantia.aplicacion.AperturaAutomaticaDelExpediente.CuotaEnMora;
import bo.aportaya.garantia.aplicacion.AperturaAutomaticaDelExpediente.Resultado;
import bo.aportaya.garantia.aplicacion.ExpedientePorCuotaEnMora;
import bo.aportaya.garantia.aplicacion.ExpedientePorCuotaEnMora.TitularNoResuelto;
import bo.aportaya.garantia.infraestructura.ConfiguracionDeCircuito;
import bo.aportaya.garantia.infraestructura.TitularDelParticipantePorHttp;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.pruebas.BaseDePrueba;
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
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

/**
 * EJEC-19d (H2.S2.M4, regla 98.8) · el titular del participante contra {@code grupos} REAL: el jar de `grupos`
 * ({@code bootJar}) corre como un proceso aparte sobre la misma PostgreSQL de la prueba, con su filtro de seguridad y su
 * verificacion de firma reales (un JWKS local firma el token de la cuenta de servicio de garantia), y el adaptador REAL
 * {@link TitularDelParticipantePorHttp} le pregunta por HTTP. Ya no hay doble del titular.
 *
 * <p>Tres niveles: correcto (participante existente, y el expediente se abre con ese usuario), limite (participante
 * inexistente: 404 del contrato; el mismo aviso dos veces: un solo expediente) e invalido (grupos caido: no se abre nada,
 * el aviso queda para el reintento y, al volver grupos, abre UNO solo; permiso equivocado 403; sin token 401).
 *
 * <p>Lo unico doble es la identidad: el token lo firma esta prueba con su propia clave y no lo emite `identidad`. No
 * cubre: Kafka, Kong ni el despliegue (el jar corre sin broker).
 */
class CU25TitularContraGruposRealTest extends BaseDeGarantia {

    private static final HttpClient HTTP = HttpClient.newHttpClient();
    private static final Base64.Encoder B64 = Base64.getUrlEncoder().withoutPadding();

    private static com.sun.net.httpserver.HttpServer jwks;
    private static KeyPair clave;
    private static int puertoDeGrupos;
    private static Process grupos;
    private static Path bitacora;

    @BeforeAll
    static void levantar() throws Exception {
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
        puertoDeGrupos = puertoLibre();
        arrancarGrupos();
    }

    @AfterAll
    static void apagarTodo() throws Exception {
        pararGrupos();
        if (jwks != null) {
            jwks.stop(0);
        }
    }

    @AfterEach
    void limpiar() throws Exception {
        if (grupos == null || !grupos.isAlive()) {
            arrancarGrupos();
        }
        fixtura.limpiar();
    }

    // ------------------------------------------------------------------ el proceso real de grupos

    private static Path jarDeGrupos() throws IOException {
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

    private static void arrancarGrupos() throws Exception {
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

    private static void pararGrupos() throws Exception {
        if (grupos != null) {
            grupos.destroy();
            if (!grupos.waitFor(15, java.util.concurrent.TimeUnit.SECONDS)) {
                grupos.destroyForcibly().waitFor();
            }
        }
    }

    private static int puertoLibre() throws IOException {
        try (var s = new ServerSocket(0, 0, InetAddress.getLoopbackAddress())) {
            return s.getLocalPort();
        }
    }

    // ------------------------------------------------------------------ token y peticiones

    private static byte[] sinSigno(byte[] entero) {
        return entero.length > 1 && entero[0] == 0 ? java.util.Arrays.copyOfRange(entero, 1, entero.length) : entero;
    }

    private static String token(String rol, String... permisos) throws Exception {
        return token(clave, rol, permisos);
    }

    private static String token(KeyPair firmante, String rol, String... permisos) throws Exception {
        String cabecera = B64.encodeToString(
                "{\"alg\":\"RS256\",\"typ\":\"JWT\",\"kid\":\"k1\"}".getBytes(StandardCharsets.UTF_8));
        String lista = String.join(
                ",", java.util.Arrays.stream(permisos).map(p -> "\"" + p + "\"").toList());
        String cuerpo = B64.encodeToString(("{\"sub\":\"" + UUID.randomUUID() + "\",\"rol\":\"" + rol
                        + "\",\"permisos\":[" + lista + "],\"dispositivo\":\"dispositivo-de-prueba\",\"iat\":"
                        + Instant.now().getEpochSecond() + ",\"exp\":"
                        + Instant.now().plusSeconds(600).getEpochSecond() + "}")
                .getBytes(StandardCharsets.UTF_8));
        var firma = Signature.getInstance("SHA256withRSA");
        firma.initSign(firmante.getPrivate());
        firma.update((cabecera + "." + cuerpo).getBytes(StandardCharsets.US_ASCII));
        return cabecera + "." + cuerpo + "." + B64.encodeToString(firma.sign());
    }

    private static HttpRequest get(UUID participante, String token) {
        var b = HttpRequest.newBuilder(URI.create(
                        "http://127.0.0.1:" + puertoDeGrupos + "/grupos/participantes/" + participante + "/titular"))
                .timeout(Duration.ofSeconds(10));
        if (token != null) {
            b.header("Authorization", "Bearer " + token);
        }
        return b.build();
    }

    private static TitularDelParticipantePorHttp adaptador() throws Exception {
        var fabrica = new org.springframework.http.client.SimpleClientHttpRequestFactory();
        fabrica.setConnectTimeout(1000);
        fabrica.setReadTimeout(5000);
        return new TitularDelParticipantePorHttp(
                RestClient.builder().requestFactory(fabrica),
                "http://127.0.0.1:" + puertoDeGrupos,
                ConfiguracionDeCircuito.porOmision(),
                CredencialDeServicio.fija(token("PARTICIPANTE", "SERVICIO_GARANTIA")));
    }

    // ------------------------------------------------------------------ el flujo de garantia

    private record Caso(UUID usuario, FixturaDeGarantia.Escenario escenario) {}

    private Caso caso() {
        UUID usuario = fixtura.usuario();
        return new Caso(usuario, fixtura.escenario(usuario));
    }

    private static CuotaEnMora cuota(Caso c, UUID eventoId) {
        var e = c.escenario();
        return new CuotaEnMora(
                eventoId,
                UUID.randomUUID(),
                e.obligacionId(),
                e.grupoId(),
                e.periodoId(),
                e.cupoId(),
                e.participanteId(),
                Dinero.de("500.00", Moneda.BOB),
                1);
    }

    private Resultado procesar(CuotaEnMora cuota, TitularDelParticipantePorHttp titulares) {
        var apertura = new AperturaAutomaticaDelExpediente(new Datos(dsl), expedienteCU);
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_garantia");
            return new ExpedientePorCuotaEnMora(titulares, apertura).procesar(cuota);
        });
    }

    private int expedientes(UUID obligacionId) {
        return contar(
                "SELECT count(*)::int FROM garantia.registro_incumplimiento WHERE obligacion_id = ?", obligacionId);
    }

    // ------------------------------------------------------------------ correcto

    @Test
    @DisplayName(
            "correcto · grupos real responde el usuario del participante y garantia abre su expediente con ese usuario")
    void participanteExistente() throws Exception {
        var c = caso();
        var titulares = adaptador();

        assertThat(titulares.usuarioDe(c.escenario().participanteId())).contains(c.usuario());
        assertThat(procesar(cuota(c, UUID.randomUUID()), titulares)).isEqualTo(Resultado.ABIERTO);

        assertThat(expedientes(c.escenario().obligacionId())).isEqualTo(1);
        assertThat(dsl.fetchOne(
                                "SELECT usuario_id FROM garantia.registro_incumplimiento WHERE obligacion_id = ?",
                                c.escenario().obligacionId())
                        .get(0, UUID.class))
                .isEqualTo(c.usuario());
    }

    // ------------------------------------------------------------------ limite

    @Test
    @DisplayName(
            "limite · el mismo aviso dos veces (y otro event_id sobre la misma obligacion) deja UN solo expediente")
    void sinDobleExpediente() throws Exception {
        var c = caso();
        var titulares = adaptador();
        UUID evento = UUID.randomUUID();

        assertThat(procesar(cuota(c, evento), titulares)).isEqualTo(Resultado.ABIERTO);
        assertThat(procesar(cuota(c, evento), titulares)).isEqualTo(Resultado.DUPLICADO);
        assertThat(procesar(cuota(c, UUID.randomUUID()), titulares)).isEqualTo(Resultado.YA_EXISTIA);

        assertThat(expedientes(c.escenario().obligacionId())).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "limite · un participante que no existe es 404 sin cuerpo en grupos real, y el adaptador dice «no se sabe»")
    void participanteInexistente() throws Exception {
        UUID fantasma = UUID.randomUUID();

        var crudo = HTTP.send(
                get(fantasma, token("PARTICIPANTE", "SERVICIO_GARANTIA")), HttpResponse.BodyHandlers.ofString());

        assertThat(crudo.statusCode()).isEqualTo(404);
        assertThat(crudo.body()).isEmpty();
        assertThat(adaptador().usuarioDe(fantasma)).isEmpty();
    }

    // ------------------------------------------------------------------ invalido

    @Test
    @DisplayName("invalido · la autorizacion la hace grupos: otro permiso 403, sin token 401, y ninguno ve el usuario")
    void autorizacionDeGrupos() throws Exception {
        var c = caso();
        UUID participante = c.escenario().participanteId();

        var otroPermiso = HTTP.send(
                get(participante, token("PARTICIPANTE", "BILLETERA_VER")), HttpResponse.BodyHandlers.ofString());
        var sinToken = HTTP.send(get(participante, null), HttpResponse.BodyHandlers.ofString());
        // Firmado con OTRA clave (no la del JWKS) y con el payload de uno bueno alterado: grupos verifica la firma.
        var otraClave = KeyPairGenerator.getInstance("RSA").generateKeyPair();
        var tokenAjeno = HTTP.send(
                get(participante, token(otraClave, "PARTICIPANTE", "SERVICIO_GARANTIA")),
                HttpResponse.BodyHandlers.ofString());
        String[] partes = token("PARTICIPANTE", "BILLETERA_VER").split("\\.");
        String payloadAlterado =
                B64.encodeToString(new String(Base64.getUrlDecoder().decode(partes[1]), StandardCharsets.UTF_8)
                        .replace("BILLETERA_VER", "SERVICIO_GARANTIA")
                        .getBytes(StandardCharsets.UTF_8));
        var payloadToqueteado = HTTP.send(
                get(participante, partes[0] + "." + payloadAlterado + "." + partes[2]),
                HttpResponse.BodyHandlers.ofString());

        assertThat(otroPermiso.statusCode()).isEqualTo(403);
        assertThat(sinToken.statusCode()).isEqualTo(401);
        assertThat(tokenAjeno.statusCode()).as("firmado con otra clave").isEqualTo(401);
        assertThat(payloadToqueteado.statusCode()).as("payload alterado").isEqualTo(401);
        assertThat(otroPermiso.body() + sinToken.body() + tokenAjeno.body() + payloadToqueteado.body())
                .doesNotContain(c.usuario().toString());
    }

    @Test
    @DisplayName(
            "invalido · grupos caido: no se abre nada (TitularNoResuelto, el aviso se reintenta); al volver grupos abre UNO solo")
    void gruposCaido() throws Exception {
        var c = caso();
        var titulares = adaptador();
        UUID evento = UUID.randomUUID();

        pararGrupos();
        assertThatThrownBy(() -> procesar(cuota(c, evento), titulares)).isInstanceOf(TitularNoResuelto.class);
        assertThat(expedientes(c.escenario().obligacionId()))
                .as("grupos caido: sin expediente")
                .isZero();

        arrancarGrupos();
        assertThat(procesar(cuota(c, evento), titulares)).isEqualTo(Resultado.ABIERTO);
        assertThat(procesar(cuota(c, evento), titulares)).isEqualTo(Resultado.DUPLICADO);
        assertThat(expedientes(c.escenario().obligacionId()))
                .as("sin doble expediente tras el reintento")
                .isEqualTo(1);
    }
}
