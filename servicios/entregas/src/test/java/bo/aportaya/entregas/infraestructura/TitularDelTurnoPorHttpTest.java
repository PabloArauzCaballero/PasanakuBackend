package bo.aportaya.entregas.infraestructura;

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

/** El cliente REAL contra los ejemplos de {@code contratos/pactos/grupos-entregas-titular-del-turno.json}. */
class TitularDelTurnoPorHttpTest {

    private static final String PACTO = "contratos/pactos/grupos-entregas-titular-del-turno.json";
    private static final UUID TURNO = UUID.fromString("e2000000-0000-4000-8000-000000000004");
    private static final CredencialDeServicio SERVICIO = CredencialDeServicio.fija("token-de-servicio-entregas");

    private HttpServer servidor;
    private final AtomicReference<String> autorizacion = new AtomicReference<>();
    private final AtomicInteger pedidos = new AtomicInteger();

    @AfterEach
    void apagar() {
        if (servidor != null) {
            servidor.stop(0);
        }
    }

    private TitularDelTurnoPorHttp contra(int estado, String cuerpo, CredencialDeServicio credencial)
            throws IOException {
        apagar();
        servidor = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        servidor.createContext("/grupos/turnos/" + TURNO + "/titular", intercambio -> {
            pedidos.incrementAndGet();
            autorizacion.set(intercambio.getRequestHeaders().getFirst("Authorization"));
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
        return new TitularDelTurnoPorHttp(
                RestClient.builder().requestFactory(fabrica),
                "http://127.0.0.1:" + servidor.getAddress().getPort(),
                credencial);
    }

    private static String ejemplo(String id) throws IOException {
        Path p = Path.of("").toAbsolutePath();
        while (p != null && !Files.isRegularFile(p.resolve(PACTO))) {
            p = p.getParent();
        }
        assertThat(p).as("el pacto existe").isNotNull();
        for (JsonNode i : new ObjectMapper()
                .readTree(Files.readString(p.resolve(PACTO), StandardCharsets.UTF_8))
                .get("interacciones")) {
            if (id.equals(i.get("id").asText())) {
                return i.get("respuesta").get("ejemplo").toString();
            }
        }
        throw new IllegalArgumentException("el pacto no tiene la interaccion " + id);
    }

    @Test
    @DisplayName("correcto · con dueño lo dice, y pregunta con la identidad de servicio")
    void conDueno() throws IOException {
        var titular = contra(200, ejemplo("con-dueno"), SERVICIO).delTurno(TURNO);

        assertThat(titular.orElseThrow().participanteId())
                .contains(UUID.fromString("e2000000-0000-4000-8000-000000000006"));
        assertThat(autorizacion.get()).isEqualTo("Bearer token-de-servicio-entregas");
    }

    @Test
    @DisplayName("limite · «sin dueño» es una respuesta, distinta de no haber contestado")
    void sinDueno() throws IOException {
        assertThat(contra(200, ejemplo("sin-dueno"), SERVICIO)
                        .delTurno(TURNO)
                        .orElseThrow()
                        .participanteId())
                .isEmpty();
    }

    @Test
    @DisplayName("invalido · otro turno, 404, 403, 500, cuerpo roto, sin el campo o contradictorio: no se sabe")
    void loQueNoSeEntiende() throws IOException {
        assertThat(contra(200, ejemplo("otro-turno"), SERVICIO).delTurno(TURNO)).isEmpty();
        for (int estado : new int[] {404, 403, 500}) {
            assertThat(contra(estado, "", SERVICIO).delTurno(TURNO))
                    .as("%d", estado)
                    .isEmpty();
        }
        String id = "{\"turnoId\":\"" + TURNO + "\"";
        for (String cuerpo : new String[] {"{", "[]", id + "}", id + ",\"tieneTitular\":true}"}) {
            assertThat(contra(200, cuerpo, SERVICIO).delTurno(TURNO)).as(cuerpo).isEmpty();
        }
    }

    @Test
    @DisplayName("invalido · sin credencial de servicio no sale la pregunta")
    void sinCredencial() throws IOException {
        assertThat(contra(200, ejemplo("con-dueno"), CredencialDeServicio.fija(""))
                        .delTurno(TURNO))
                .isEmpty();
        assertThat(pedidos.get()).isZero();
    }
}
