package bo.aportaya.organizador.infraestructura;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.organizador.dominio.AdministradoresDeGrupo.Respuesta;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * dec9 lote5 · el adaptador REAL {@link AdministradoresDeGrupoPorHttp} contra un DOBLE declarado del contrato
 * {@code consultarSiAdministroElGrupo} de {@code grupos} (regla 65), en tres niveles: correcto, limite e invalido.
 * Solo un 200 con {@code administra} booleano y el mismo grupo es una respuesta; lo demas es SIN_RESPUESTA.
 * El {@code grupos} real contestandole a este adaptador se ejerce en el despliegue de ensayo.
 */
class AdministradoresDeGrupoPorHttpTest {

    private static final UUID GRUPO = UUID.fromString("d9150000-0000-4000-8000-000000000001");
    private static final UUID YO = UUID.fromString("d9150000-0000-4000-8000-000000000002");

    private record Doble(HttpServer servidor, String url) implements AutoCloseable {
        @Override
        public void close() {
            servidor.stop(0);
        }
    }

    private static Doble doble(int estado, String cuerpo, long demoraMs) throws Exception {
        var servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        servidor.createContext("/", intercambio -> {
            try {
                if (demoraMs > 0) {
                    Thread.sleep(demoraMs);
                }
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
        return new Doble(servidor, "http://127.0.0.1:" + servidor.getAddress().getPort());
    }

    private static Respuesta pregunta(Doble d) {
        var fabrica = new SimpleClientHttpRequestFactory();
        fabrica.setConnectTimeout(300);
        fabrica.setReadTimeout(400);
        return new AdministradoresDeGrupoPorHttp(RestClient.builder().requestFactory(fabrica), d.url())
                .consultar(GRUPO, YO);
    }

    private static String cuerpo(String administra, UUID grupo) {
        return "{\"grupoId\":\"" + grupo + "\",\"administra\":" + administra + "}";
    }

    @Test
    @DisplayName("CORRECTO · administra:true del mismo grupo es ADMINISTRA; administra:false es NO_ADMINISTRA")
    void correcto() throws Exception {
        try (var d = doble(200, cuerpo("true", GRUPO), 0)) {
            assertThat(pregunta(d)).isEqualTo(Respuesta.ADMINISTRA);
        }
        try (var d = doble(200, cuerpo("false", GRUPO), 0)) {
            assertThat(pregunta(d)).isEqualTo(Respuesta.NO_ADMINISTRA);
        }
    }

    @Test
    @DisplayName("LIMITE · respuesta de OTRO grupo, tipo equivocado o campo ausente: SIN_RESPUESTA, nunca ADMINISTRA")
    void limite() throws Exception {
        try (var d = doble(200, cuerpo("true", UUID.randomUUID()), 0)) {
            assertThat(pregunta(d)).isEqualTo(Respuesta.SIN_RESPUESTA);
        }
        try (var d = doble(200, cuerpo("\"true\"", GRUPO), 0)) {
            assertThat(pregunta(d)).isEqualTo(Respuesta.SIN_RESPUESTA);
        }
        try (var d = doble(200, "{\"grupoId\":\"" + GRUPO + "\"}", 0)) {
            assertThat(pregunta(d)).isEqualTo(Respuesta.SIN_RESPUESTA);
        }
    }

    @Test
    @DisplayName("INVALIDO · 403, 404, 500, JSON ilegible, respuesta lenta y servicio caido: SIN_RESPUESTA")
    void invalido() throws Exception {
        for (int estado : new int[] {403, 404, 500}) {
            try (var d = doble(estado, "{\"codigo\":\"X\"}", 0)) {
                assertThat(pregunta(d)).isEqualTo(Respuesta.SIN_RESPUESTA);
            }
        }
        try (var d = doble(200, "esto no es json", 0)) {
            assertThat(pregunta(d)).isEqualTo(Respuesta.SIN_RESPUESTA);
        }
        try (var d = doble(200, cuerpo("true", GRUPO), 1500)) {
            assertThat(pregunta(d)).isEqualTo(Respuesta.SIN_RESPUESTA);
        }
        Doble caido;
        try (var d = doble(200, cuerpo("true", GRUPO), 0)) {
            caido = d;
        }
        assertThat(pregunta(caido)).isEqualTo(Respuesta.SIN_RESPUESTA);
    }
}
