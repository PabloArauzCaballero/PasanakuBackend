package bo.aportaya.aportes.infraestructura.clientes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.web.clientes.ConfiguracionDeCircuito;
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
 * La mitad CONSUMIDORA del pacto {@code aportes-grupos-titular-para-cobro}: el adaptador real contra un servidor HTTP que
 * responde los ejemplos del pacto. La productora es de {@code grupos} y todavia no existe.
 */
class TitularParaCobroPorHttpTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final CredencialDeServicio SERVICIO = CredencialDeServicio.fija("token-de-servicio-aportes");
    private static final UUID PARTICIPANTE = UUID.fromString("d1490000-0000-4000-8000-000000000001");
    private static final UUID PERIODO = UUID.fromString("d1490000-0000-4000-8000-000000000002");
    private static final UUID PERSONA = UUID.fromString("d1490000-0000-4000-8000-000000000003");
    private static final String PACTO = "aportes-grupos-titular-para-cobro";

    private HttpServer servidor;
    private volatile int estado = 200;
    private volatile String cuerpo = "{}";
    private volatile long demoraMs = 0;
    private final AtomicReference<String> autorizacion = new AtomicReference<>();
    private final AtomicReference<String> consulta = new AtomicReference<>();
    private final AtomicInteger peticiones = new AtomicInteger();

    private void arrancar() throws IOException {
        apagar();
        servidor = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        servidor.createContext("/", intercambio -> {
            peticiones.incrementAndGet();
            autorizacion.set(intercambio.getRequestHeaders().getFirst("Authorization"));
            consulta.set(intercambio.getRequestURI().getRawPath() + "?"
                    + intercambio.getRequestURI().getRawQuery());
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
    }

    @AfterEach
    void apagar() {
        if (servidor != null) {
            servidor.stop(0);
            servidor = null;
        }
    }

    private static String ejemplo(String interaccion) throws IOException {
        Path p = Path.of("").toAbsolutePath();
        String ruta = "contratos/pactos/" + PACTO + ".json";
        while (p != null && !Files.isRegularFile(p.resolve(ruta))) {
            p = p.getParent();
        }
        assertThat(p).as("el pacto existe").isNotNull();
        JsonNode pacto = JSON.readTree(Files.readString(p.resolve(ruta), StandardCharsets.UTF_8));
        for (JsonNode i : pacto.path("interacciones")) {
            if (interaccion.equals(i.path("id").asText())) {
                return i.at("/respuesta/ejemplo").toString();
            }
        }
        throw new IllegalStateException("el pacto no tiene " + interaccion);
    }

    private TitularParaCobroPorHttp adaptador(CredencialDeServicio credencial) {
        var fabrica = new SimpleClientHttpRequestFactory();
        fabrica.setConnectTimeout(500);
        fabrica.setReadTimeout(400);
        return new TitularParaCobroPorHttp(
                RestClient.builder().requestFactory(fabrica),
                "http://127.0.0.1:" + servidor.getAddress().getPort(),
                "+59170000000",
                ConfiguracionDeCircuito.porOmision(),
                credencial);
    }

    @Test
    @DisplayName(
            "CORRECTO · el ejemplo del pacto da la persona de hoy y el período abierto, con la identidad de servicio")
    void correcto() throws Exception {
        arrancar();
        cuerpo = ejemplo("periodo-abierto");

        var titular = adaptador(SERVICIO).titular(PARTICIPANTE, PERIODO).orElseThrow();

        assertThat(titular.usuarioId()).isEqualTo(PERSONA);
        assertThat(titular.periodoAbierto()).isTrue();
        assertThat(titular.rotulo().orElseThrow().periodoNumero()).isEqualTo(3);
        assertThat(autorizacion.get()).isEqualTo("Bearer token-de-servicio-aportes");
        assertThat(consulta.get())
                .startsWith("/grupos/participantes/" + PARTICIPANTE + "/periodos/" + PERIODO + "/titular-para-cobro");
    }

    @Test
    @DisplayName("LIMITE · período cancelado, y sin el nombre del grupo: son respuestas válidas")
    void limite() throws Exception {
        arrancar();
        cuerpo = ejemplo("periodo-cancelado");
        assertThat(adaptador(SERVICIO)
                        .titular(PARTICIPANTE, PERIODO)
                        .orElseThrow()
                        .periodoAbierto())
                .isFalse();

        cuerpo = ejemplo("periodo-abierto").replaceAll(",\"grupoNombre.*}", "}");
        assertThat(adaptador(SERVICIO)
                        .titular(PARTICIPANTE, PERIODO)
                        .orElseThrow()
                        .rotulo())
                .isEmpty();
    }

    @Test
    @DisplayName(
            "INVALIDO · otra participación, otro período, sin persona, ilegible, 403, 404 de una ruta que no existe, 500, demora o sin credencial: vacío")
    void invalido() throws Exception {
        arrancar();
        cuerpo = ejemplo("periodo-abierto");
        assertThat(adaptador(SERVICIO).titular(UUID.randomUUID(), PERIODO))
                .as("otra participacion")
                .isEmpty();
        assertThat(adaptador(SERVICIO).titular(PARTICIPANTE, UUID.randomUUID()))
                .as("otro periodo")
                .isEmpty();
        peticiones.set(0);
        assertThat(adaptador(CredencialDeServicio.fija("")).titular(PARTICIPANTE, PERIODO))
                .as("sin credencial")
                .isEmpty();
        for (String malo : new String[] {
            ejemplo("periodo-abierto").replace(PERSONA.toString(), "x"),
            ejemplo("periodo-abierto").replace("\"usuarioId\"", "\"otro\""),
            ejemplo("periodo-abierto").replace(":true", ":\"true\""),
            "[]",
            "no es json",
            ""
        }) {
            cuerpo = malo;
            assertThat(adaptador(SERVICIO).titular(PARTICIPANTE, PERIODO))
                    .as(malo)
                    .isEmpty();
        }
        cuerpo = ejemplo("periodo-abierto");
        for (int codigo : new int[] {403, 404, 500, 503}) {
            estado = codigo;
            assertThat(adaptador(SERVICIO).titular(PARTICIPANTE, PERIODO))
                    .as("" + codigo)
                    .isEmpty();
        }
        estado = 200;
        demoraMs = 1500;
        assertThat(adaptador(SERVICIO).titular(PARTICIPANTE, PERIODO))
                .as("demora")
                .isEmpty();
    }

    @Test
    @DisplayName("rechaza arrancar habilitado sin la cuenta de servicio: ofrecería un pago automático que no cobra")
    void sinCuentaDeServicioNoArranca() {
        assertThatThrownBy(() -> new TitularParaCobroPorHttp(
                        RestClient.builder(), "http://x", "", ConfiguracionDeCircuito.porOmision(), SERVICIO))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("APORTES_SERVICIO_TELEFONO");
    }

    @Test
    @DisplayName("LIMITE · el 404 del pacto, sin cuerpo, es una respuesta: no hay a quien cobrarle")
    void yaNoParticipa() throws Exception {
        arrancar();
        estado = 404;
        cuerpo = "";

        var titular = adaptador(SERVICIO).titular(PARTICIPANTE, PERIODO).orElseThrow();

        assertThat(titular.periodoAbierto()).isFalse();
        assertThat(titular.usuarioId()).isNull();
    }
}
