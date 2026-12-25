package bo.aportaya.garantia.infraestructura;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * EJEC-19d · el adaptador HTTP hacia {@code grupos} contra un servidor local REAL del JDK (no un mock del cliente) que
 * sirve los ejemplos del pacto {@code contratos/pactos/garantia-grupos-titular-del-participante.json}, en tres niveles:
 * correcto, limite (participante inexistente, respuesta de otro participante, circuito) e invalido (5xx, cuerpo ilegible,
 * timeout, caido, sin credencial). Aca se prueba el lado CONSUMIDOR; el productor lo cubren las pruebas de `grupos`.
 */
class TitularDelParticipantePorHttpTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final UUID PARTICIPANTE = UUID.fromString("d1900000-0000-4000-8000-000000000001");
    private static final UUID USUARIO = UUID.fromString("d1900000-0000-4000-8000-000000000002");
    private static final CredencialDeServicio SERVICIO = CredencialDeServicio.fija("token-de-servicio-garantia");

    private HttpServer servidor;
    private final AtomicReference<String> autorizacion = new AtomicReference<>();
    private final AtomicInteger llamadas = new AtomicInteger();

    @AfterEach
    void apagar() {
        if (servidor != null) {
            servidor.stop(0);
        }
    }

    private static Path raiz(String archivo) {
        Path p = Path.of("").toAbsolutePath();
        while (p != null && !Files.isRegularFile(p.resolve(archivo))) {
            p = p.getParent();
        }
        assertThat(p).as("existe %s", archivo).isNotNull();
        return p.resolve(archivo);
    }

    private static JsonNode interaccion(String id) throws IOException {
        var pacto = JSON.readTree(Files.readString(
                raiz("contratos/pactos/garantia-grupos-titular-del-participante.json"), StandardCharsets.UTF_8));
        for (JsonNode i : pacto.get("interacciones")) {
            if (id.equals(i.get("id").asText())) {
                return i;
            }
        }
        throw new IllegalStateException("sin interaccion " + id);
    }

    private TitularDelParticipantePorHttp contra(int estado, String cuerpo, long demoraMs, CredencialDeServicio cred)
            throws IOException {
        servidor = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        servidor.createContext("/grupos/participantes/" + PARTICIPANTE + "/titular", intercambio -> {
            llamadas.incrementAndGet();
            autorizacion.set(intercambio.getRequestHeaders().getFirst("Authorization"));
            try {
                Thread.sleep(demoraMs);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            byte[] bytes = cuerpo.getBytes(StandardCharsets.UTF_8);
            intercambio.getResponseHeaders().add("Content-Type", "application/json");
            intercambio.sendResponseHeaders(estado, bytes.length == 0 ? -1 : bytes.length);
            if (bytes.length > 0) {
                intercambio.getResponseBody().write(bytes);
            }
            intercambio.close();
        });
        servidor.start();
        var fabrica = new SimpleClientHttpRequestFactory();
        fabrica.setConnectTimeout(500);
        fabrica.setReadTimeout(400);
        return new TitularDelParticipantePorHttp(
                RestClient.builder().requestFactory(fabrica),
                "http://127.0.0.1:" + servidor.getAddress().getPort(),
                cred);
    }

    private TitularDelParticipantePorHttp contra(int estado, String cuerpo, long demoraMs) throws IOException {
        return contra(estado, cuerpo, demoraMs, SERVICIO);
    }

    private static String ejemplo(String id) throws IOException {
        return JSON.writeValueAsString(interaccion(id).get("respuesta").get("ejemplo"));
    }

    @Test
    @DisplayName("CORRECTO · Dado el ejemplo del pacto · Cuando se pregunta el titular · Entonces sale el usuario")
    void correcto() throws Exception {
        assertThat(contra(200, ejemplo("existe"), 0).usuarioDe(PARTICIPANTE)).contains(USUARIO);
    }

    @Test
    @DisplayName(
            "CU-66 · el candidato sale con su grupo y si esta al dia; un 404 es que no existe; caido, sin permiso o sin esos datos lanza")
    void candidato() throws Exception {
        assertThat(contra(200, ejemplo("existe"), 0).candidato(PARTICIPANTE)).hasValueSatisfying(c -> {
            assertThat(c.usuarioId()).isEqualTo(USUARIO);
            assertThat(c.grupoId()).isEqualTo(UUID.fromString("d1900000-0000-4000-8000-000000000003"));
            assertThat(c.vigente()).isTrue();
        });
        apagar();
        assertThat(contra(404, "", 0).candidato(PARTICIPANTE)).isEmpty();
        apagar();
        String deAntes = "{\"participanteId\":\"%s\",\"usuarioId\":\"%s\"}".formatted(PARTICIPANTE, USUARIO);
        for (var falla : java.util.Map.of(500, "{}", 403, "{}", 200, deAntes).entrySet()) {
            var adaptador = contra(falla.getKey(), falla.getValue(), 0);
            org.assertj.core.api.Assertions.assertThatThrownBy(() -> adaptador.candidato(PARTICIPANTE))
                    .isInstanceOf(RuntimeException.class);
            apagar();
        }
    }

    @Test
    @DisplayName("CORRECTO · la pregunta viaja con el token de la identidad de servicio de garantia (regla 98.6)")
    void conIdentidadDeServicio() throws Exception {
        assertThat(contra(200, ejemplo("existe"), 0).usuarioDe(PARTICIPANTE)).isPresent();
        assertThat(autorizacion.get()).isEqualTo("Bearer token-de-servicio-garantia");
    }

    @Test
    @DisplayName("LIMITE · participante inexistente (404 del pacto) · vacio: no se abre nada y el broker reintenta")
    void inexistente() throws Exception {
        assertThat(contra(404, "", 0).usuarioDe(PARTICIPANTE)).isEmpty();
        assertThat(llamadas.get()).as("un 404 no se reintenta en el adaptador").isEqualTo(1);
    }

    @Test
    @DisplayName(
            "LIMITE · grupos responde por OTRO participante · vacio: nunca un expediente contra el titular equivocado")
    void respuestaDeOtroParticipante() throws Exception {
        assertThat(contra(200, ejemplo("otro-participante"), 0).usuarioDe(PARTICIPANTE))
                .isEmpty();
    }

    @Test
    @DisplayName("INVALIDO · grupos responde 500, 403, JSON roto o sin usuarioId · vacio")
    void respuestasMalas() throws Exception {
        assertThat(contra(500, "{}", 0).usuarioDe(PARTICIPANTE)).isEmpty();
        apagar();
        assertThat(contra(403, "{}", 0).usuarioDe(PARTICIPANTE)).isEmpty();
        apagar();
        assertThat(contra(200, "no es json", 0).usuarioDe(PARTICIPANTE)).isEmpty();
        apagar();
        assertThat(contra(200, "{\"participanteId\":\"" + PARTICIPANTE + "\"}", 0)
                        .usuarioDe(PARTICIPANTE))
                .isEmpty();
    }

    @Test
    @DisplayName("INVALIDO · grupos tarda mas que el timeout · vacio y no cuelga el hilo")
    void timeout() throws Exception {
        long antes = System.nanoTime();

        assertThat(contra(200, ejemplo("existe"), 1500).usuarioDe(PARTICIPANTE)).isEmpty();
        assertThat((System.nanoTime() - antes) / 1_000_000).isLessThan(1200);
    }

    @Test
    @DisplayName("INVALIDO · grupos apagado (nadie escucha) · vacio")
    void apagado() throws Exception {
        var adaptador = contra(200, ejemplo("existe"), 0);
        servidor.stop(0);
        servidor = null;

        assertThat(adaptador.usuarioDe(PARTICIPANTE)).isEmpty();
    }

    @Test
    @DisplayName("INVALIDO · sin credencial de servicio no sale la peticion: vacio, falla cerrado")
    void sinCredencial() throws Exception {
        var sin = contra(200, ejemplo("existe"), 0, CredencialDeServicio.ninguna());

        assertThat(sin.usuarioDe(PARTICIPANTE)).isEmpty();
        assertThat(llamadas.get()).isZero();
    }

    @Test
    @DisplayName(
            "LIMITE · diez fallos seguidos abren el circuito: la siguiente pregunta no sale a la red (degradacion declarada)")
    void circuitoAbierto() throws Exception {
        var adaptador = contra(500, "{}", 0);
        for (int i = 0; i < 10; i++) {
            assertThat(adaptador.usuarioDe(PARTICIPANTE)).isEmpty();
        }
        assertThat(adaptador.estadoDelCircuito())
                .isEqualTo(io.github.resilience4j.circuitbreaker.CircuitBreaker.State.OPEN);
        int antes = llamadas.get();

        assertThat(adaptador.usuarioDe(PARTICIPANTE)).isEmpty();
        assertThat(llamadas.get()).as("con el circuito abierto no hay peticion").isEqualTo(antes);
    }

    @Test
    @DisplayName(
            "PACTO · los campos que usa el consumidor existen en el OpenAPI REAL de grupos (consultarTitularDelParticipante)")
    void pactoContraElProductor() throws Exception {
        String grupos = Files.readString(
                raiz("servicios/grupos/src/main/resources/openapi/grupos.yaml"), StandardCharsets.UTF_8);
        assertThat(grupos)
                .contains("/grupos/participantes/{participanteId}/titular:")
                .contains("operationId: consultarTitularDelParticipante");
        int i = grupos.indexOf("    TitularDelParticipante:");
        String esquema = grupos.substring(i, grupos.indexOf("\n    ActividadEnGrupos:", i));
        for (JsonNode campo : interaccion("existe").get("respuesta").get("campos")) {
            assertThat(esquema).as("TitularDelParticipante.%s", campo.asText()).contains(campo.asText() + ":");
        }
        assertThat(esquema)
                .contains("required: [participanteId, usuarioId, grupoId, vigente]")
                .contains("additionalProperties: false");
    }
}
